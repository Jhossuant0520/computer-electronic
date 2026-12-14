package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Locale;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Fail-fast: el bootstrap solo puede operar contra el schema {@code computer_electronic}.
 * Usa la URL JDBC efectiva del {@link DataSource} (no solo properties).
 */
@Component
@Profile("bootstrap")
public class BootstrapDatasourceGuard {

    public static final String REQUIRED_SCHEMA = "computer_electronic";
    public static final String FORBIDDEN_SCHEMA = "solarfishdb";

    private static final Logger logger = LoggerFactory.getLogger(BootstrapDatasourceGuard.class);

    private final DataSource dataSource;

    public BootstrapDatasourceGuard(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /**
     * @throws BootstrapDatasourceException si el destino no es exactamente {@link #REQUIRED_SCHEMA}
     */
    public void assertComputerElectronicOnly() {
        String jdbcUrl = resolveJdbcUrl(dataSource);
        String schema = extractSchemaName(jdbcUrl);

        if (!StringUtils.hasText(schema)) {
            logger.error("event=bootstrap_datasource_blocked reason=schema_unresolvable");
            throw new BootstrapDatasourceException(
                "No se pudo identificar el schema JDBC. Bootstrap bloqueado.");
        }

        String normalized = schema.toLowerCase(Locale.ROOT);
        logger.info("event=bootstrap_datasource_check schema={}", normalized);

        if (FORBIDDEN_SCHEMA.equals(normalized)) {
            logger.error("event=bootstrap_datasource_blocked reason=forbidden_schema schema={}", normalized);
            throw new BootstrapDatasourceException(
                "Bootstrap bloqueado: la conexión apunta a '" + FORBIDDEN_SCHEMA
                    + "'. Solo se permite '" + REQUIRED_SCHEMA + "'.");
        }

        if (!REQUIRED_SCHEMA.equals(normalized)) {
            logger.error("event=bootstrap_datasource_blocked reason=unexpected_schema schema={}", normalized);
            throw new BootstrapDatasourceException(
                "Bootstrap bloqueado: schema '" + normalized
                    + "' no permitido. Solo se permite '" + REQUIRED_SCHEMA + "'.");
        }
    }

    static String resolveJdbcUrl(DataSource dataSource) {
        if (dataSource == null) {
            return null;
        }
        try (Connection connection = dataSource.getConnection()) {
            String url = connection.getMetaData().getURL();
            return url;
        } catch (SQLException ex) {
            logger.error("event=bootstrap_datasource_blocked reason=connection_metadata_failed");
            throw new BootstrapDatasourceException(
                "No se pudo obtener la URL JDBC efectiva del DataSource. Bootstrap bloqueado.");
        }
    }

    /**
     * Extrae el nombre de schema/catalog de una URL JDBC MySQL/MariaDB típica.
     * No registra la URL completa (puede contener parámetros sensibles).
     */
    static String extractSchemaName(String jdbcUrl) {
        if (!StringUtils.hasText(jdbcUrl)) {
            return null;
        }
        String url = jdbcUrl.trim();
        int schemeIdx = url.indexOf("://");
        if (schemeIdx < 0) {
            return null;
        }
        String afterScheme = url.substring(schemeIdx + 3);
        int slash = afterScheme.indexOf('/');
        if (slash < 0 || slash == afterScheme.length() - 1) {
            return null;
        }
        String pathAndQuery = afterScheme.substring(slash + 1);
        int query = pathAndQuery.indexOf('?');
        String schema = query >= 0 ? pathAndQuery.substring(0, query) : pathAndQuery;
        int semi = schema.indexOf(';');
        if (semi >= 0) {
            schema = schema.substring(0, semi);
        }
        schema = schema.trim();
        while (schema.endsWith("/")) {
            schema = schema.substring(0, schema.length() - 1);
        }
        return schema.isEmpty() ? null : schema;
    }

    public static final class BootstrapDatasourceException extends RuntimeException {
        public BootstrapDatasourceException(String message) {
            super(message);
        }
    }
}
