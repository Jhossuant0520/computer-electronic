package com.ce.dbmigrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.flywaydb.core.api.ErrorCode;
import org.flywaydb.core.api.ErrorDetails;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.exception.FlywayValidateException;
import org.flywaydb.core.api.logging.Log;
import org.flywaydb.core.api.logging.LogFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DbMigrateMainTest {

    @TempDir
    Path temp;

    @AfterEach
    void reset() {
        DbMigrateMain.resetSeams();
    }

    @Test
    void infoDoesNotConnectAndChecksPackagedBytes() throws Exception {
        AtomicInteger connects = new AtomicInteger();
        DbMigrateMain.connector = (url, user, password) -> {
            connects.incrementAndGet();
            throw new SQLException("no se debe conectar");
        };
        Path log = temp.resolve("info.log");
        Captured captured = run(
            new String[] {"info"},
            Map.of(
                "CE_FLYWAY_PASSWORD", TestSecrets.PASSWORD,
                "CE_FLYWAY_URL", "jdbc:mariadb://127.0.0.1:1/ce_acme",
                "CE_CONFIG_FILE", temp.resolve("ausente.properties").toString(),
                "CE_DB_MIGRATE_LOG", log.toString()));
        assertEquals(ExitCode.OK, captured.code);
        assertEquals(0, connects.get());
        assertTrue(captured.out.contains("conexion=no"));
        assertTrue(captured.out.contains("integridad=correcta"));
        assertTrue(captured.out.contains("V1__baseline_computer_electronic.sql"));
        assertTrue(captured.out.contains("V2__seed_required_roles.sql"));
        String hash = Hashes.sha256(source("V1__baseline_computer_electronic.sql"));
        assertTrue(captured.out.contains(hash));
        assertSecretFree(captured, log);
    }

    @ParameterizedTest
    @ValueSource(strings = {"clean", "repair", "baseline", "undo", "CLEAN", "Undo"})
    void rejectsDisabledCommands(String command) throws Exception {
        Captured captured = run(new String[] {command}, Map.of("CE_FLYWAY_PASSWORD", TestSecrets.PASSWORD));
        assertEquals(ExitCode.CONFIG, captured.code);
        assertTrue(captured.err.contains("deshabilitado"));
        assertSecretFree(captured, null);
    }

    @Test
    void doesNotEchoCredentialsPassedAsArguments() throws Exception {
        Captured captured = run(
            new String[] {"migrate", TestSecrets.PASSWORD},
            Map.of());
        assertEquals(ExitCode.CONFIG, captured.code);
        assertSecretFree(captured, null);
    }

    @Test
    void missingFlywayUrlIsConfigurationFailure() throws Exception {
        Captured captured = run(new String[] {"validate"}, Map.of("CE_FLYWAY_USER", "ce_migrate"));
        assertEquals(ExitCode.CONFIG, captured.code);
        assertTrue(captured.err.contains("CE_FLYWAY_URL"));
    }

    @Test
    void rejectsHostPortForbiddenSchemaAndLegacyFallbackBeforeConnecting() throws Exception {
        assertBlocked(
            "jdbc:mariadb://db.interno:3306/ce_acme",
            "jdbc:mysql://localhost:3306/ce_acme",
            "ce_acme",
            "host");
        assertBlocked(
            "jdbc:mariadb://127.0.0.1:3307/ce_acme",
            "jdbc:mysql://localhost:3306/ce_acme",
            "ce_acme",
            "puerto");
        assertBlocked(
            "jdbc:mariadb://localhost:3306/solarfishdb",
            "jdbc:mysql://localhost:3306/solarfishdb",
            "solarfishdb",
            "prohibido");
        assertBlocked(
            "jdbc:mariadb://localhost:3306/computer_electronic",
            "jdbc:mysql://localhost:3306/computer_electronic",
            null,
            "no aplica un schema por defecto");
    }

    @Test
    void validateSucceedsWhenSelectDatabaseMatchesAndDoesNotMigrate() throws Exception {
        AtomicInteger connects = new AtomicInteger();
        AtomicInteger validates = new AtomicInteger();
        AtomicInteger migrates = new AtomicInteger();
        DbMigrateMain.connector = (url, user, password) -> {
            connects.incrementAndGet();
            assertFalse(url.contains(TestSecrets.PASSWORD));
            return FakeJdbc.database("ce_acme", sql -> assertEquals("SELECT DATABASE()", sql));
        };
        DbMigrateMain.migrationsOverride = new MigrationOperations() {
            @Override
            public void validate(String url, String user, String password, String schema) {
                validates.incrementAndGet();
                assertEquals("ce_acme", schema);
                assertFalse(password.equals(""));
            }

            @Override
            public void migrate(String url, String user, String password, String schema) {
                migrates.incrementAndGet();
            }
        };
        Path log = temp.resolve("ok.log");
        Captured captured = run(new String[] {"validate"}, validEnvironment(log));
        assertEquals(ExitCode.OK, captured.code);
        assertEquals(1, connects.get());
        assertEquals(1, validates.get());
        assertEquals(0, migrates.get());
        assertTrue(captured.out.contains("event=db_migrate_ok comando=validate schema=ce_acme"));
        assertSecretFree(captured, log);
    }

    @Test
    void databaseMismatchDoesNotCallFlyway() throws Exception {
        AtomicInteger migrates = new AtomicInteger();
        DbMigrateMain.connector = (url, user, password) -> FakeJdbc.database("otra_base", sql -> { });
        DbMigrateMain.migrationsOverride = new MigrationOperations() {
            @Override
            public void validate(String url, String user, String password, String schema) {
                migrates.incrementAndGet();
            }

            @Override
            public void migrate(String url, String user, String password, String schema) {
                migrates.incrementAndGet();
            }
        };
        Captured captured = run(new String[] {"migrate"}, validEnvironment(temp.resolve("mismatch.log")));
        assertEquals(ExitCode.CONFIG, captured.code);
        assertEquals(0, migrates.get());
        assertTrue(captured.err.contains("otra_base"));
        assertSecretFree(captured, temp.resolve("mismatch.log"));
    }

    @Test
    void connectionFailureIsElevenAndRedacted() throws Exception {
        DbMigrateMain.connector = (url, user, password) -> {
            throw new SQLException("Access denied " + password + " " + url, "28000", 1045);
        };
        Path log = temp.resolve("conn.log");
        Captured captured = run(new String[] {"migrate"}, validEnvironment(log));
        assertEquals(ExitCode.CONNECTION, captured.code);
        assertTrue(captured.err.contains("exit=11"));
        assertSecretFree(captured, log);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "22", "333"})
    void shortPasswordsDoNotReachOutputOrLogs(String password) throws Exception {
        DbMigrateMain.connector = (url, user, secret) -> {
            throw new SQLException(
                "Access denied (using password: " + secret + ") " + url
                    + "\n\tat org.mariadb.jdbc.Driver.connect(Driver.java:9)"
                    + "\n\tat java.lang.Thread.run(Thread.java:9)",
                "28000",
                1045);
        };
        Path log = temp.resolve("short-" + password.length() + ".log");
        Captured captured = run(new String[] {"migrate"}, environmentFor(password, log));
        assertEquals(ExitCode.CONNECTION, captured.code);
        String logText = Files.readString(log);
        assertFalse(captured.out.contains(password), "stdout");
        assertFalse(captured.err.contains(password), "stderr");
        assertFalse(logText.contains(password), "log");
        assertFalse(captured.err.contains("at org.mariadb"));
        assertFalse(captured.err.contains("Driver.java"));
        assertFalse(captured.err.contains("at java."));
        assertFalse(logText.contains("at org.mariadb"));
        assertFalse(logText.contains("Driver.java"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "22", "333", TestSecrets.PASSWORD})
    void flywayAndMariadbMessagesHideThePassword(String password) throws Exception {
        Redactor redactor = new Redactor();
        redactor.secret(password);
        Path log = temp.resolve("flyway-log-" + password.length() + ".log");
        ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        ByteArrayOutputStream errBytes = new ByteArrayOutputStream();
        try (ConsoleOutput console = ConsoleOutput.open(
            new MapEnvironment(Map.of("CE_DB_MIGRATE_LOG", log.toString())),
            new PrintStream(outBytes, true, StandardCharsets.UTF_8),
            new PrintStream(errBytes, true, StandardCharsets.UTF_8),
            redactor)) {
            FlywayLogBridge.install(redactor, console);
            Log flyway = LogFactory.getLog(FlywayLogBridge.class);
            flyway.error(
                "MariaDB " + password,
                new SQLException(
                    "using password: " + password
                        + "\n\tat org.mariadb.jdbc.Driver.connect(Driver.java:9)"
                        + "\n\tat java.lang.Thread.run(Thread.java:9)"));
        } finally {
            LogFactory.setLogCreator(type -> silentFlywayLog());
        }
        String out = outBytes.toString(StandardCharsets.UTF_8);
        String err = errBytes.toString(StandardCharsets.UTF_8);
        String logText = Files.readString(log);
        assertFalse(out.contains(password), "stdout");
        assertFalse(err.contains(password), "stderr");
        assertFalse(logText.contains(password), "log");
        assertFalse((out + err + logText).contains("at org.mariadb"));
        assertFalse((out + err + logText).contains("Driver.java"));
        assertFalse((out + err + logText).contains("at java."));
    }

    @Test
    void validationAndMigrationAndUnexpectedCodes() throws Exception {
        DbMigrateMain.connector = (url, user, password) -> FakeJdbc.database("ce_acme", sql -> { });
        DbMigrateMain.migrationsOverride = new MigrationOperations() {
            @Override
            public void validate(String url, String user, String password, String schema) {
                throw new FlywayValidateException(
                    new ErrorDetails(new ErrorCode() { }, "checksum " + TestSecrets.PASSWORD),
                    "validar " + url);
            }

            @Override
            public void migrate(String url, String user, String password, String schema) {
                throw new IllegalStateException("inesperado " + TestSecrets.PASSWORD);
            }
        };
        Path validateLog = temp.resolve("validate.log");
        Captured validate = run(new String[] {"validate"}, validEnvironment(validateLog));
        assertEquals(ExitCode.VALIDATION, validate.code);
        assertTrue(validate.err.contains("exit=20"));
        assertSecretFree(validate, validateLog);

        Path migrateLog = temp.resolve("migrate.log");
        Captured migrate = run(new String[] {"migrate"}, validEnvironment(migrateLog));
        assertEquals(ExitCode.UNEXPECTED, migrate.code);
        assertTrue(migrate.err.contains("exit=70"));
        assertSecretFree(migrate, migrateLog);

        DbMigrateMain.migrationsOverride = new MigrationOperations() {
            @Override
            public void validate(String url, String user, String password, String schema) {
                throw new FlywayException("fallo sql " + TestSecrets.PASSWORD);
            }

            @Override
            public void migrate(String url, String user, String password, String schema) {
                throw new FlywayException("fallo sql " + TestSecrets.PASSWORD);
            }
        };
        Captured flywayMigrate = run(new String[] {"migrate"}, validEnvironment(temp.resolve("flyway.log")));
        assertEquals(ExitCode.MIGRATION, flywayMigrate.code);
        assertSecretFree(flywayMigrate, temp.resolve("flyway.log"));
    }

    private void assertBlocked(String flywayUrl, String applicationUrl, String expected, String fragment) throws Exception {
        AtomicInteger connects = new AtomicInteger();
        DbMigrateMain.connector = (url, user, password) -> {
            connects.incrementAndGet();
            throw new SQLException("no se debe conectar");
        };
        Path file = temp.resolve("block-" + Math.abs(flywayUrl.hashCode()) + ".properties");
        StringBuilder text = new StringBuilder();
        text.append("spring.datasource.url=").append(applicationUrl).append('\n');
        if (expected != null) {
            text.append("app.bootstrap.expected-schema=").append(expected).append('\n');
        }
        text.append("DB_PASSWORD=").append(TestSecrets.PASSWORD).append('\n');
        Files.writeString(file, text.toString());
        Path log = temp.resolve("block-" + Math.abs(flywayUrl.hashCode()) + ".log");
        Map<String, String> env = new HashMap<>();
        env.put("CE_FLYWAY_URL", flywayUrl);
        env.put("CE_FLYWAY_USER", "ce_migrate");
        env.put("CE_FLYWAY_PASSWORD", TestSecrets.PASSWORD);
        env.put("CE_CONFIG_FILE", file.toString());
        env.put("CE_DB_MIGRATE_LOG", log.toString());
        Captured captured = run(new String[] {"migrate"}, env);
        assertEquals(ExitCode.CONFIG, captured.code, captured.err);
        assertEquals(0, connects.get());
        assertTrue(captured.err.contains(fragment), captured.err);
        assertSecretFree(captured, log);
    }

    private Map<String, String> validEnvironment(Path log) throws Exception {
        return environmentFor(TestSecrets.PASSWORD, log);
    }

    private Map<String, String> environmentFor(String password, Path log) throws Exception {
        Path file = temp.resolve(log.getFileName() + ".properties");
        Files.writeString(file, """
            spring.datasource.url=jdbc:mysql://localhost:3306/ce_acme
            DB_URL=jdbc:mysql://127.0.0.1:3306/ce_acme
            app.bootstrap.expected-schema=ce_acme
            DB_PASSWORD=%s
            """.formatted(password));
        Map<String, String> env = new HashMap<>();
        env.put("CE_FLYWAY_URL", "jdbc:mariadb://[::1]/ce_acme");
        env.put("CE_FLYWAY_USER", "ce_migrate");
        env.put("CE_FLYWAY_PASSWORD", password);
        env.put("CE_CONFIG_FILE", file.toString());
        env.put("CE_DB_MIGRATE_LOG", log.toString());
        return env;
    }

    private Captured run(String[] args, Map<String, String> env) {
        ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        ByteArrayOutputStream errBytes = new ByteArrayOutputStream();
        int code = DbMigrateMain.run(
            args,
            new MapEnvironment(env),
            new PrintStream(outBytes, true, StandardCharsets.UTF_8),
            new PrintStream(errBytes, true, StandardCharsets.UTF_8));
        return new Captured(
            code,
            outBytes.toString(StandardCharsets.UTF_8),
            errBytes.toString(StandardCharsets.UTF_8));
    }

    private static void assertSecretFree(Captured captured, Path log) throws Exception {
        String logText = log != null && Files.exists(log) ? Files.readString(log) : "";
        TestSecrets.assertAbsent(captured.out, captured.err, logText);
        assertFalse(captured.out.contains("jdbc:"));
        assertFalse(captured.err.contains("jdbc:"));
        assertFalse(logText.contains("jdbc:"));
    }

    private static Path source(String name) {
        return Path.of("..", "computerElectronicBackend", "src", "main", "resources", "db", "flyway", name)
            .toAbsolutePath()
            .normalize();
    }

    private static Log silentFlywayLog() {
        return new Log() {
            @Override
            public boolean isDebugEnabled() {
                return false;
            }

            @Override
            public void debug(String message) {
            }

            @Override
            public void info(String message) {
            }

            @Override
            public void warn(String message) {
            }

            @Override
            public void error(String message) {
            }

            @Override
            public void error(String message, Exception exception) {
            }

            @Override
            public void notice(String message) {
            }
        };
    }

    private record Captured(int code, String out, String err) {
    }
}
