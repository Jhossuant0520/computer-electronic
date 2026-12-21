package com.ce.dbmigrate;

import java.nio.charset.StandardCharsets;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;

/**
 * Misma política que el perfil Maven {@code db-migrate}.
 * No expone clean, repair, baseline ni undo.
 */
public final class FlywayMigrationService implements MigrationOperations {

    private final Redactor redactor;
    private final ConsoleOutput console;

    public FlywayMigrationService(Redactor redactor, ConsoleOutput console) {
        this.redactor = redactor;
        this.console = console;
    }

    @Override
    public void validate(String url, String user, String password, String schema) {
        flyway(url, user, password, schema).validate();
    }

    @Override
    public void migrate(String url, String user, String password, String schema) {
        flyway(url, user, password, schema).migrate();
    }

    private Flyway flyway(String url, String user, String password, String schema) {
        FlywayLogBridge.install(redactor, console);
        return configuration(url, user, password, schema).load();
    }

    public static FluentConfiguration configuration(String url, String user, String password, String schema) {
        return baseConfiguration(schema).dataSource(url, user, password);
    }

    /** Configuración sin datasource, para comprobar las banderas sin abrir una conexión. */
    public static FluentConfiguration baseConfiguration(String schema) {
        return Flyway.configure()
            .locations("classpath:db/flyway")
            .encoding(StandardCharsets.UTF_8)
            .baselineOnMigrate(false)
            .validateOnMigrate(true)
            .cleanDisabled(true)
            .cleanOnValidationError(false)
            .outOfOrder(false)
            .createSchemas(false)
            .failOnMissingLocations(true)
            .validateMigrationNaming(true)
            .connectRetries(0)
            .loggers("console")
            .schemas(schema)
            .defaultSchema(schema);
    }
}
