package com.ce.dbmigrate;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/** Después de conectar, el schema real tiene que ser el esperado. No migra si no coincide. */
public final class DatabaseTargetCheck {

    private final JdbcConnector connector;

    public DatabaseTargetCheck(JdbcConnector connector) {
        this.connector = connector;
    }

    public void assertCurrentDatabase(String url, String user, String password, String expectedSchema) {
        try (Connection connection = connector.connect(url, user, password);
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT DATABASE()")) {
            if (!result.next()) {
                throw new RunnerFailure(ExitCode.CONFIG, "No se pudo leer el schema de la conexión.");
            }
            String actual = result.getString(1);
            if (!expectedSchema.equals(actual)) {
                throw new RunnerFailure(
                    ExitCode.CONFIG,
                    "La base conectada (" + sanitize(actual) + ") no coincide con "
                        + SchemaContract.EXPECTED_SCHEMA_PROPERTY + ".");
            }
        } catch (SQLException ex) {
            throw new RunnerFailure(ExitCode.CONNECTION, "No se pudo conectar o autenticar.", ex);
        }
    }

    static String sanitize(String name) {
        if (name == null || name.isBlank()) {
            return "(ninguno)";
        }
        return name.replaceAll("[^A-Za-z0-9_]", "?");
    }
}
