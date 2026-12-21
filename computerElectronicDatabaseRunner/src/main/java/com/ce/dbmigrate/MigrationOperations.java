package com.ce.dbmigrate;

/** Operaciones de Flyway que este ejecutor sí expone. */
public interface MigrationOperations {

    void validate(String url, String user, String password, String schema);

    void migrate(String url, String user, String password, String schema);
}
