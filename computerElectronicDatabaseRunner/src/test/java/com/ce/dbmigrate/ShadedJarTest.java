package com.ce.dbmigrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Driver;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ShadedJarTest {

    @TempDir
    Path temp;

    @Test
    void shadedJarKeepsOnlyFlywayMigrationsAndLoadsMariaDb() throws Exception {
        Path jar = Path.of("database", "ce-db-migrate.jar").toAbsolutePath().normalize();
        Path targetJar = Path.of("target", "ce-db-migrate.jar").toAbsolutePath().normalize();
        assertTrue(Files.isRegularFile(jar));
        assertEquals(Hashes.sha256(targetJar), Hashes.sha256(jar));

        Path sourceDir = Path.of("..", "computerElectronicBackend", "src", "main", "resources", "db", "flyway")
            .toAbsolutePath()
            .normalize();
        Set<String> historical = new HashSet<>();
        try (var files = Files.list(Path.of(
            "..", "computerElectronicBackend", "src", "main", "resources", "db", "migration"))) {
            files.forEach(file -> historical.add(file.getFileName().toString()));
        }

        List<String> sqlEntries = new ArrayList<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            String manifestText = read(zip, "META-INF/MANIFEST.MF");
            assertTrue(manifestText.contains("Main-Class: com.ce.dbmigrate.DbMigrateMain"));

            String plugins = read(zip, "META-INF/services/org.flywaydb.core.extensibility.Plugin");
            assertTrue(plugins.contains("org.flywaydb.database.mysql.mariadb.MariaDBDatabaseType"));
            assertTrue(plugins.contains("org.flywaydb.database.mysql.MySQLDatabaseType"));
            assertTrue(plugins.contains("org.flywaydb.core.internal.database.h2.H2DatabaseType"));

            String driver = read(zip, "META-INF/services/java.sql.Driver");
            assertTrue(driver.contains("org.mariadb.jdbc.Driver"));

            Properties versions = new Properties();
            versions.load(new InputStreamReader(
                zip.getInputStream(zip.getEntry("META-INF/maven/org.flywaydb/flyway-core/pom.properties")),
                StandardCharsets.UTF_8));
            assertEquals("11.7.2", versions.getProperty("version"));
            versions.clear();
            versions.load(new InputStreamReader(
                zip.getInputStream(zip.getEntry("META-INF/maven/org.mariadb.jdbc/mariadb-java-client/pom.properties")),
                StandardCharsets.UTF_8));
            assertEquals("3.5.8", versions.getProperty("version"));

            Properties checksums = new Properties();
            checksums.load(new InputStreamReader(
                zip.getInputStream(zip.getEntry("META-INF/ce-db-migrations.properties")),
                StandardCharsets.UTF_8));

            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                assertFalse(name.startsWith("org/springframework/boot/"), name);
                assertFalse(name.equals("com/mysql/cj/jdbc/Driver.class"), name);
                assertFalse(name.contains("db/migration/"), name);
                for (String historicalName : historical) {
                    assertFalse(name.endsWith(historicalName), name);
                }
                if (name.endsWith(".sql")) {
                    sqlEntries.add(name);
                    byte[] packaged = zip.getInputStream(entry).readAllBytes();
                    String fileName = Path.of(name).getFileName().toString();
                    byte[] source = Files.readAllBytes(sourceDir.resolve(fileName));
                    assertTrue(java.util.Arrays.equals(source, packaged), fileName);
                    assertEquals(Hashes.sha256(source), checksums.getProperty(fileName).trim(), fileName);
                }
            }
        }
        assertEquals(
            List.of(
                "db/flyway/V1__baseline_computer_electronic.sql",
                "db/flyway/V2__seed_required_roles.sql"),
            sqlEntries.stream().sorted().toList());

        try (URLClassLoader loader = new URLClassLoader(
            new URL[] {jar.toUri().toURL()},
            ClassLoader.getPlatformClassLoader())) {
            Class<?> driverClass = Class.forName("org.mariadb.jdbc.Driver", true, loader);
            Driver driver = (Driver) driverClass.getDeclaredConstructor().newInstance();
            assertTrue(driver.acceptsURL("jdbc:mariadb://127.0.0.1:1/ce_acme"));
            assertFalse(driver.acceptsURL("jdbc:h2:mem:ce"));
            Class.forName("org.flywaydb.database.mysql.mariadb.MariaDBDatabaseType", true, loader);
            Class.forName("org.flywaydb.database.mysql.MySQLDatabaseType", true, loader);
        }
    }

    @Test
    void packagedInfoDoesNotConnectAndDoesNotPrintTheSentinel() throws Exception {
        Path jar = Path.of("database", "ce-db-migrate.jar").toAbsolutePath().normalize();
        Path log = temp.resolve("jar-info.log");
        ProcessResult result = javaJar(jar, log, "info");
        TestSecrets.assertAbsent(result.out, result.err, readLog(log));
        assertEquals(0, result.code, result.out + result.err);
        assertTrue(result.out.contains("conexion=no"));
        assertTrue(result.out.contains("integridad=correcta"));
        assertFalse(result.out.contains("jdbc:"));
    }

    @Test
    void scriptsResolveTheBackendConfigWithoutConnecting() throws Exception {
        Path install = temp.resolve("install");
        Path database = install.resolve("database");
        Files.createDirectories(database);
        Files.createDirectories(install.resolve("backend"));
        Files.copy(Path.of("database", "ce-db-migrate.jar"), database.resolve("ce-db-migrate.jar"));
        Files.copy(Path.of("database", "migrar-base-de-datos.bat"), database.resolve("migrar-base-de-datos.bat"));
        Files.copy(Path.of("database", "migrar-base-de-datos.sh"), database.resolve("migrar-base-de-datos.sh"));
        Files.writeString(install.resolve("backend").resolve("application-local.properties"), """
            spring.datasource.url=jdbc:mysql://10.4.4.4:3306/ce_acme
            DB_URL=jdbc:mysql://10.4.4.4:3306/ce_acme
            app.bootstrap.expected-schema=ce_acme
            DB_PASSWORD=1
            """);

        Path jarLog = temp.resolve("layout-jar.log");
        ProcessResult jar = launch(installCommand(database.resolve("ce-db-migrate.jar"), jarLog, "validate"));
        assertBackendFileWasRead(jar, jarLog);

        Path batLog = temp.resolve("layout-bat.log");
        ProcessBuilder bat = installCommand(null, batLog, "validate");
        bat.command("cmd", "/c", database.resolve("migrar-base-de-datos.bat").toString(), "validate");
        assertBackendFileWasRead(launch(bat), batLog);

        Path bash = Path.of("C:/Program Files/Git/bin/bash.exe");
        if (Files.isRegularFile(bash)) {
            Path shLog = temp.resolve("layout-sh.log");
            ProcessBuilder shell = installCommand(null, shLog, "validate");
            shell.command(
                bash.toString(),
                database.resolve("migrar-base-de-datos.sh").toString(),
                "validate");
            assertBackendFileWasRead(launch(shell), shLog);
        }
    }

    @Test
    void windowsScriptInfoDoesNotPrintTheSentinel() throws Exception {
        Path log = temp.resolve("script-info.log");
        Path config = temp.resolve("ausente.properties");
        List<String> command = List.of(
            "cmd",
            "/c",
            "database\\migrar-base-de-datos.bat",
            "info");
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(Path.of("").toAbsolutePath().toFile());
        builder.environment().put("CE_DB_MIGRATE_LOG", log.toString());
        builder.environment().put("CE_CONFIG_FILE", config.toString());
        builder.environment().put("CE_FLYWAY_PASSWORD", TestSecrets.PASSWORD);
        builder.environment().remove("CE_FLYWAY_URL");
        builder.environment().remove("DB_URL");
        builder.environment().remove("DB_PASSWORD");
        ProcessResult result = waitFor(builder);
        String logText = readLog(log);
        TestSecrets.assertAbsent(result.out, result.err, logText);
        assertEquals(0, result.code, result.out + result.err);
        assertTrue(result.out.contains("conexion=no"), result.out);
        assertFalse(logText.contains("jdbc:"));
    }

    private ProcessBuilder installCommand(Path jar, Path log, String command) {
        ProcessBuilder builder = new ProcessBuilder();
        builder.directory(temp.toFile());
        if (jar != null) {
            String binary = System.getProperty("os.name", "").toLowerCase().contains("win") ? "java.exe" : "java";
            builder.command(
                Path.of(System.getProperty("java.home"), "bin", binary).toString(),
                "-Dfile.encoding=UTF-8",
                "-jar",
                jar.toString(),
                command);
        }
        var env = builder.environment();
        env.keySet().removeIf(key -> key != null && (
            key.equalsIgnoreCase("CE_CONFIG_FILE")
                || key.equalsIgnoreCase("CE_FLYWAY_URL")
                || key.equalsIgnoreCase("CE_FLYWAY_USER")
                || key.equalsIgnoreCase("CE_FLYWAY_PASSWORD")
                || key.equalsIgnoreCase("DB_URL")
                || key.equalsIgnoreCase("DB_PASSWORD")
                || key.equalsIgnoreCase("DB_USERNAME")));
        env.put("CE_FLYWAY_URL", "jdbc:mariadb://127.0.0.1:3306/ce_acme");
        env.put("CE_FLYWAY_USER", "ce_migrate");
        env.put("CE_FLYWAY_PASSWORD", "1");
        env.put("CE_DB_MIGRATE_LOG", log.toString());
        return builder;
    }

    private static void assertBackendFileWasRead(ProcessResult result, Path log) throws Exception {
        String logText = readLog(log);
        String combined = result.out + result.err + logText;
        assertEquals(ExitCode.CONFIG, result.code, combined);
        assertTrue(combined.contains("host"), combined);
        assertFalse(combined.contains("1"), combined);
        assertFalse(combined.contains("at org.mariadb"));
        assertFalse(combined.contains("at java."));
    }

    private static ProcessResult launch(ProcessBuilder builder) throws Exception {
        return waitFor(builder);
    }

    private ProcessResult javaJar(Path jar, Path log, String... args) throws Exception {
        String binary = System.getProperty("os.name", "").toLowerCase().contains("win") ? "java.exe" : "java";
        Path java = Path.of(System.getProperty("java.home"), "bin", binary);
        List<String> command = new ArrayList<>();
        command.add(java.toString());
        command.add("-Dfile.encoding=UTF-8");
        command.add("-jar");
        command.add(jar.toString());
        command.addAll(List.of(args));
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(temp.toFile());
        builder.environment().put("CE_DB_MIGRATE_LOG", log.toString());
        builder.environment().put("CE_FLYWAY_PASSWORD", TestSecrets.PASSWORD);
        builder.environment().remove("CE_FLYWAY_URL");
        builder.environment().remove("CE_FLYWAY_USER");
        builder.environment().remove("DB_URL");
        builder.environment().remove("DB_PASSWORD");
        return waitFor(builder);
    }

    private static ProcessResult waitFor(ProcessBuilder builder) throws Exception {
        builder.redirectErrorStream(false);
        Process process = builder.start();
        StringBuilder err = new StringBuilder();
        Thread errThread = new Thread(() -> {
            try {
                err.append(new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8));
            } catch (Exception ignored) {
                err.append("no se pudo leer stderr");
            }
        });
        errThread.start();
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        boolean finished = process.waitFor(30, TimeUnit.SECONDS);
        errThread.join(5_000);
        if (!finished) {
            process.destroyForcibly();
            throw new AssertionError("El proceso no terminó. Posible intento de conexión.");
        }
        return new ProcessResult(process.exitValue(), out, err.toString());
    }

    private static String read(ZipFile zip, String name) throws Exception {
        return new String(zip.getInputStream(zip.getEntry(name)).readAllBytes(), StandardCharsets.UTF_8);
    }

    private static String readLog(Path log) throws Exception {
        return Files.exists(log) ? Files.readString(log) : "";
    }

    private record ProcessResult(int code, String out, String err) {
    }
}
