package com.ce.dbmigrate;

import java.io.PrintStream;
import java.sql.DriverManager;

/**
 * Ejecutor portátil. {@code info} no abre JDBC.
 * {@code validate} y {@code migrate} comprueban el contrato de schema y después {@code SELECT DATABASE()}.
 */
public final class DbMigrateMain {

    /** Sustituible en pruebas. La ejecución normal usa el driver de MariaDB. */
    static JdbcConnector connector = DriverManager::getConnection;

    /** Si es nulo, validate y migrate usan Flyway. Los tests no deben dejar el valor puesto. */
    static MigrationOperations migrationsOverride;

    private DbMigrateMain() {
    }

    public static void main(String[] args) {
        int code = run(args, EnvironmentVariables.system(), System.out, System.err);
        System.exit(code);
    }

    public static int run(String[] args, EnvironmentVariables env, PrintStream out, PrintStream err) {
        Redactor redactor = new Redactor();
        String command = null;
        try (ConsoleOutput console = ConsoleOutput.open(env, out, err, redactor)) {
            try {
                command = Commands.parse(args);
                absorbCredentials(env, redactor);
                if ("info".equals(command)) {
                    MigrationInventory.report(console);
                    return ExitCode.OK;
                }
                PreparedRun prepared = prepare(env, redactor);
                new DatabaseTargetCheck(connector).assertCurrentDatabase(
                    prepared.flywayUrl(),
                    prepared.user(),
                    prepared.password(),
                    prepared.expectedSchema());
                MigrationOperations migrations = migrationsOverride != null
                    ? migrationsOverride
                    : new FlywayMigrationService(redactor, console);
                if ("validate".equals(command)) {
                    migrations.validate(
                        prepared.flywayUrl(), prepared.user(), prepared.password(), prepared.expectedSchema());
                } else {
                    migrations.migrate(
                        prepared.flywayUrl(), prepared.user(), prepared.password(), prepared.expectedSchema());
                }
                console.info("event=db_migrate_ok comando=" + command + " schema=" + prepared.expectedSchema());
                return ExitCode.OK;
            } catch (RunnerFailure failure) {
                reportControlled(console, redactor, failure);
                return failure.exitCode();
            } catch (Throwable unexpected) {
                int code = ErrorClassifier.classify(unexpected, command);
                console.error(ErrorClassifier.publicMessage(unexpected, redactor, code));
                return code;
            }
        } catch (RunnerFailure failure) {
            err.println(redactor.apply(failure.getMessage()));
            return failure.exitCode();
        }
    }

    public static void resetSeams() {
        connector = DriverManager::getConnection;
        migrationsOverride = null;
    }

    private static void reportControlled(ConsoleOutput console, Redactor redactor, RunnerFailure failure) {
        String text = failure.getMessage() == null ? "" : failure.getMessage();
        if (failure.getCause() != null) {
            text = text + " " + ErrorClassifier.brief(failure.getCause(), redactor);
        }
        String safe = redactor.apply(text);
        if (failure.exitCode() == ExitCode.OK) {
            console.info(safe);
            return;
        }
        console.error("event=db_migrate_failed reason=controlado exit=" + failure.exitCode() + " " + safe);
    }

    private static void absorbCredentials(EnvironmentVariables env, Redactor redactor) {
        redactor.secret(env.get("CE_FLYWAY_PASSWORD"));
        redactor.secret(env.get("CE_FLYWAY_USER"));
        redactor.secret(env.get("CE_FLYWAY_URL"));
        redactor.secret(env.get("DB_PASSWORD"));
        redactor.secret(env.get("DB_USERNAME"));
        redactor.secret(env.get("DB_URL"));
        redactor.secret(env.get("spring.datasource.password"));
    }

    private static PreparedRun prepare(EnvironmentVariables env, Redactor redactor) {
        String flywayUrl = trimToNull(env.get("CE_FLYWAY_URL"));
        String user = trimToNull(env.get("CE_FLYWAY_USER"));
        String password = env.get("CE_FLYWAY_PASSWORD");
        redactor.secret(flywayUrl);
        redactor.secret(user);
        redactor.secret(password);
        if (flywayUrl == null) {
            throw new RunnerFailure(ExitCode.CONFIG, "Falta CE_FLYWAY_URL.");
        }
        if (user == null) {
            throw new RunnerFailure(ExitCode.CONFIG, "Falta CE_FLYWAY_USER.");
        }
        if (password == null || password.isEmpty()) {
            throw new RunnerFailure(ExitCode.CONFIG, "Falta CE_FLYWAY_PASSWORD.");
        }
        InstallationConfig config = InstallationConfig.load(InstallationConfig.resolveFile(env), env, redactor);
        SchemaContract.assertAligned(flywayUrl, config.applicationUrl(), config.expectedSchema());
        return new PreparedRun(flywayUrl, user, password, config.expectedSchema());
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private record PreparedRun(String flywayUrl, String user, String password, String expectedSchema) {
    }
}
