package com.ce.dbmigrate;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Las tres referencias de la instalación tienen que describir la misma base.
 * No existe el fallback heredado a {@code computer_electronic}.
 */
public final class SchemaContract {

    public static final String EXPECTED_SCHEMA_PROPERTY = "app.bootstrap.expected-schema";
    public static final String FORBIDDEN_SCHEMA = "solarfishdb";
    public static final Set<String> SYSTEM_SCHEMAS = Set.of(
        "mysql", "information_schema", "performance_schema", "sys", "test");
    public static final Pattern SCHEMA_FORMAT = Pattern.compile("^[a-z][a-z0-9_]{0,63}$");

    private SchemaContract() {
    }

    public static void assertAligned(String flywayUrl, String applicationUrl, String expectedSchema) {
        String expected = requireExpected(expectedSchema);
        JdbcEndpoint flyway = JdbcEndpoint.parse(flywayUrl, JdbcEndpoint.Role.FLYWAY);
        JdbcEndpoint application = JdbcEndpoint.parse(applicationUrl, JdbcEndpoint.Role.APPLICATION);
        requireName(expected);
        requireName(flyway.schema());
        requireName(application.schema());
        if (!expected.equals(flyway.schema()) || !expected.equals(application.schema())) {
            throw new RunnerFailure(
                ExitCode.CONFIG,
                "CE_FLYWAY_URL, la URL de la aplicación y "
                    + EXPECTED_SCHEMA_PROPERTY
                    + " no describen la misma base.");
        }
        if (!flyway.canonicalHost().equals(application.canonicalHost())) {
            throw new RunnerFailure(
                ExitCode.CONFIG,
                "El host de CE_FLYWAY_URL y el de la URL de la aplicación no coinciden.");
        }
        if (flyway.port() != application.port()) {
            throw new RunnerFailure(
                ExitCode.CONFIG,
                "El puerto de CE_FLYWAY_URL ("
                    + flyway.port()
                    + ") y el de la URL de la aplicación ("
                    + application.port()
                    + ") no coinciden.");
        }
    }

    public static String requireExpected(String expectedSchema) {
        if (expectedSchema == null || expectedSchema.isBlank()) {
            throw new RunnerFailure(
                ExitCode.CONFIG,
                "Falta " + EXPECTED_SCHEMA_PROPERTY + ". Este ejecutor no aplica un schema por defecto.");
        }
        return expectedSchema.trim();
    }

    public static void requireName(String schema) {
        if (schema == null || !SCHEMA_FORMAT.matcher(schema).matches()) {
            throw new RunnerFailure(
                ExitCode.CONFIG,
                "El nombre de schema no cumple la convención "
                    + "(solo letras minúsculas ASCII, números y guion bajo).");
        }
        String lower = schema.toLowerCase(Locale.ROOT);
        if (FORBIDDEN_SCHEMA.equals(lower) || SYSTEM_SCHEMAS.contains(lower)) {
            throw new RunnerFailure(ExitCode.CONFIG, "El schema '" + schema + "' está prohibido.");
        }
    }
}
