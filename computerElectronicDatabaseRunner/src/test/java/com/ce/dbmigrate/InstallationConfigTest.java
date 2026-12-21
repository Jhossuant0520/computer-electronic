package com.ce.dbmigrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class InstallationConfigTest {

    @TempDir
    Path temp;

    @Test
    void resolvesPlaceholderAndKeepsExplicitSchema() throws Exception {
        Path file = write("""
            spring.datasource.url=${DB_URL}
            DB_URL=jdbc:mysql://localhost:3306/ce_acme
            app.bootstrap.expected-schema=ce_acme
            DB_PASSWORD=%s
            """.formatted(TestSecrets.PASSWORD));
        InstallationConfig config = InstallationConfig.load(file, new MapEnvironment(Map.of()), new Redactor());
        assertEquals("jdbc:mysql://localhost:3306/ce_acme", config.applicationUrl());
        assertEquals("ce_acme", config.expectedSchema());
    }

    @Test
    void usesDbUrlWhenSpringUrlIsAbsent() throws Exception {
        Path file = write("""
            DB_URL=jdbc:mysql://127.0.0.1:3306/ce_acme
            app.bootstrap.expected-schema=ce_acme
            """);
        InstallationConfig config = InstallationConfig.load(file, new MapEnvironment(Map.of()), new Redactor());
        assertEquals("jdbc:mysql://127.0.0.1:3306/ce_acme", config.applicationUrl());
    }

    @Test
    void rejectsDisagreementBetweenApplicationUrls() throws Exception {
        Path file = write("""
            spring.datasource.url=jdbc:mysql://10.0.0.5:3306/ce_acme
            DB_URL=jdbc:mysql://10.0.0.8:3306/ce_acme
            app.bootstrap.expected-schema=ce_acme
            """);
        RunnerFailure failure = assertThrows(
            RunnerFailure.class,
            () -> InstallationConfig.load(file, new MapEnvironment(Map.of()), new Redactor()));
        assertEquals(ExitCode.CONFIG, failure.exitCode());
        assertTrue(failure.getMessage().contains("spring.datasource.url"));
    }

    @Test
    void doesNotFallBackWhenExpectedSchemaIsMissingOrBlank() throws Exception {
        Path missing = write("""
            spring.datasource.url=jdbc:mysql://localhost:3306/computer_electronic
            DB_URL=jdbc:mysql://localhost:3306/computer_electronic
            """);
        RunnerFailure absent = assertThrows(
            RunnerFailure.class,
            () -> InstallationConfig.load(missing, new MapEnvironment(Map.of()), new Redactor()));
        assertTrue(absent.getMessage().contains("no aplica un schema por defecto"));

        Path blank = write("""
            spring.datasource.url=jdbc:mysql://localhost:3306/computer_electronic
            app.bootstrap.expected-schema=
            """);
        RunnerFailure empty = assertThrows(
            RunnerFailure.class,
            () -> InstallationConfig.load(blank, new MapEnvironment(Map.of()), new Redactor()));
        assertTrue(empty.getMessage().contains("no aplica un schema por defecto"));
    }

    @Test
    void rejectsUnresolvedPlaceholder() throws Exception {
        Path file = write("""
            spring.datasource.url=${DB_URL_AUSENTE}
            app.bootstrap.expected-schema=ce_acme
            """);
        RunnerFailure failure = assertThrows(
            RunnerFailure.class,
            () -> InstallationConfig.load(file, new MapEnvironment(Map.of()), new Redactor()));
        assertEquals(ExitCode.CONFIG, failure.exitCode());
        assertTrue(failure.getMessage().contains("marcador"));
    }

    @Test
    void defaultConfigPathIsTheBackendFile() throws Exception {
        assertEquals(
            Path.of("backend", "application-local.properties"),
            InstallationConfig.resolveFile(new MapEnvironment(Map.of())));
        Path explicit = temp.resolve("backend").resolve("application-local.properties");
        assertEquals(
            explicit,
            InstallationConfig.resolveFile(new MapEnvironment(Map.of("CE_CONFIG_FILE", explicit.toString()))));

        String bat = Files.readString(Path.of("database", "migrar-base-de-datos.bat"));
        String shell = Files.readString(Path.of("database", "migrar-base-de-datos.sh"));
        assertTrue(bat.contains("..\\backend\\application-local.properties"));
        assertTrue(shell.contains("../backend/application-local.properties"));
        assertFalse(bat.toLowerCase().contains("\\config\\"));
        assertFalse(shell.contains("/config/"));
    }

    @Test
    void environmentOverridesPlaceholderFromTheFile() throws Exception {
        Path file = write("""
            spring.datasource.url=${DB_URL}
            DB_URL=jdbc:mysql://localhost:3306/desde_archivo
            app.bootstrap.expected-schema=ce_acme
            """);
        InstallationConfig config = InstallationConfig.load(
            file,
            new MapEnvironment(Map.of("DB_URL", "jdbc:mysql://localhost:3306/ce_acme")),
            new Redactor());
        assertEquals("jdbc:mysql://localhost:3306/ce_acme", config.applicationUrl());
    }

    private Path write(String text) throws Exception {
        Path file = temp.resolve("application-local.properties");
        Files.writeString(file, text);
        return file;
    }
}
