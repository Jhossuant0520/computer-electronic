package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Fail-fast: el bootstrap solo opera contra el schema esperado de la instalación.
 * <p>
 * El schema esperado se declara con {@value #EXPECTED_SCHEMA_PROPERTY} (normalmente en el
 * {@code application-local.properties} de {@code CE_CONFIG_FILE}). Se compara con el schema
 * real de la conexión JDBC: {@link Connection#getCatalog()} (con fallback a
 * {@link Connection#getSchema()}) y, cuando es posible, con el schema de la URL.
 * <ul>
 *   <li>Propiedad definida: debe coincidir exactamente con el schema real, sin convertir
 *       mayúsculas (en Linux/MariaDB {@code CE_X} y {@code ce_x} son bases distintas).</li>
 *   <li>Propiedad ausente (transición): solo se admite {@value #LEGACY_DEFAULT_SCHEMA}, con aviso.</li>
 *   <li>Propiedad vacía o con formato inválido: bloqueo.</li>
 *   <li>El schema real y el esperado deben cumplir {@code ^[a-z][a-z0-9_]{0,63}$} (ASCII en
 *       minúsculas). Un schema real con mayúsculas o caracteres Unicode se bloquea.</li>
 *   <li>{@value #FORBIDDEN_SCHEMA} y los schemas de sistema están bloqueados siempre
 *       (también con otra capitalización).</li>
 * </ul>
 * La validación ocurre al invocar {@link #assertExpectedSchema()}, no al construir el bean.
 * Los mensajes y logs nunca incluyen la URL JDBC ni credenciales.
 */
@Component
@Profile("bootstrap")
public class BootstrapDatasourceGuard {

    public static final String EXPECTED_SCHEMA_PROPERTY = "app.bootstrap.expected-schema";
    /** Único schema admitido cuando la propiedad falta (solo durante la transición). */
    public static final String LEGACY_DEFAULT_SCHEMA = "computer_electronic";
    public static final String FORBIDDEN_SCHEMA = "solarfishdb";
    /** Schemas de sistema del motor. Nunca son un destino válido. */
    public static final Set<String> SYSTEM_SCHEMAS = Set.of(
        "mysql", "information_schema", "performance_schema", "sys", "test");

    /** Convención del nombre de schema, válida para el esperado y para el real. */
    private static final Pattern SCHEMA_FORMAT = Pattern.compile("^[a-z][a-z0-9_]{0,63}$");
    private static final Pattern NON_ASCII_NAME_CHARS = Pattern.compile("[^A-Za-z0-9_]");

    private static final Logger logger = LoggerFactory.getLogger(BootstrapDatasourceGuard.class);

    private final DataSource dataSource;
    private final Environment environment;

    public BootstrapDatasourceGuard(DataSource dataSource, Environment environment) {
        this.dataSource = dataSource;
        this.environment = environment;
    }

    /**
     * @throws BootstrapDatasourceException si la configuración del schema esperado es inválida
     *     o si el schema real no es el esperado.
     */
    public void assertExpectedSchema() {
        String expected = resolveExpectedSchema();

        ConnectionFacts facts = readConnectionFacts(dataSource);
        String actual = sanitize(facts.schema());

        if (!StringUtils.hasText(actual)) {
            logger.error("event=bootstrap_datasource_blocked reason=schema_unresolvable");
            throw new BootstrapDatasourceException(
                "No se pudo identificar el schema JDBC. Bootstrap bloqueado.");
        }

        String urlSchema = extractSchemaName(facts.url());
        if (StringUtils.hasText(urlSchema) && !actual.equals(sanitize(urlSchema))) {
            logger.error("event=bootstrap_datasource_blocked reason=catalog_url_mismatch");
            throw new BootstrapDatasourceException(
                "Bootstrap bloqueado: el schema de la conexión no coincide con el de la URL JDBC.");
        }

        logger.info("event=bootstrap_datasource_check schema={} expected={}",
            actual, expected != null ? expected : "legacy_default");

        // Bloqueos permanentes: sin importar la capitalización (actual solo tiene ASCII tras sanitize).
        String actualLower = actual.toLowerCase(Locale.ROOT);
        if (FORBIDDEN_SCHEMA.equals(actualLower)) {
            logger.error("event=bootstrap_datasource_blocked reason=forbidden_schema schema={}", actual);
            throw new BootstrapDatasourceException(
                "Bootstrap bloqueado: la conexión apunta a '" + FORBIDDEN_SCHEMA + "'.");
        }
        if (SYSTEM_SCHEMAS.contains(actualLower)) {
            logger.error("event=bootstrap_datasource_blocked reason=system_schema schema={}", actual);
            throw new BootstrapDatasourceException(
                "Bootstrap bloqueado: '" + actual + "' es un schema de sistema.");
        }

        // El nombre real cumple la misma convención que el esperado. Sin conversión de mayúsculas:
        // en Linux/MariaDB CE_X y ce_x son bases distintas.
        if (!SCHEMA_FORMAT.matcher(actual).matches()) {
            logger.error("event=bootstrap_datasource_blocked reason=schema_invalid_format schema={}", actual);
            throw new BootstrapDatasourceException(
                "Bootstrap bloqueado: el schema '" + actual
                    + "' no cumple la convención (solo letras minúsculas ASCII, números y guion bajo).");
        }

        if (expected != null) {
            if (!expected.equals(actual)) {
                logger.error("event=bootstrap_datasource_blocked reason=unexpected_schema schema={} expected={}",
                    actual, expected);
                throw new BootstrapDatasourceException(
                    "Bootstrap bloqueado: schema '" + actual + "' no permitido. Se esperaba '"
                        + expected + "' (" + EXPECTED_SCHEMA_PROPERTY + ").");
            }
            return;
        }

        // Propiedad ausente: transición. Solo el schema histórico.
        if (!LEGACY_DEFAULT_SCHEMA.equals(actual)) {
            logger.error("event=bootstrap_datasource_blocked reason=expected_schema_missing schema={}", actual);
            throw new BootstrapDatasourceException(
                "Bootstrap bloqueado: schema '" + actual + "' no permitido. Define "
                    + EXPECTED_SCHEMA_PROPERTY + " con el schema de esta instalación.");
        }
        logger.warn("event=bootstrap_expected_schema_legacy_default property={} schema={}",
            EXPECTED_SCHEMA_PROPERTY, actual);
    }

    /**
     * @return el schema esperado normalizado, o {@code null} si la propiedad no está definida.
     */
    private String resolveExpectedSchema() {
        if (!environment.containsProperty(EXPECTED_SCHEMA_PROPERTY)) {
            return null;
        }
        String raw;
        try {
            raw = environment.getProperty(EXPECTED_SCHEMA_PROPERTY);
        } catch (IllegalArgumentException ex) {
            logger.error("event=bootstrap_datasource_blocked reason=expected_schema_invalid");
            throw new BootstrapDatasourceException(
                "Bootstrap bloqueado: " + EXPECTED_SCHEMA_PROPERTY + " tiene un valor no resuelto.");
        }
        if (!StringUtils.hasText(raw)) {
            logger.error("event=bootstrap_datasource_blocked reason=expected_schema_blank");
            throw new BootstrapDatasourceException(
                "Bootstrap bloqueado: " + EXPECTED_SCHEMA_PROPERTY
                    + " está vacía. Defínela o elimínala.");
        }
        // Solo se recortan espacios laterales. Sin conversión de mayúsculas: el valor se compara
        // exactamente con el schema real.
        String candidate = raw.trim();
        String safe = sanitize(candidate);
        String safeLower = safe.toLowerCase(Locale.ROOT); // safe es ASCII
        if (FORBIDDEN_SCHEMA.equals(safeLower) || SYSTEM_SCHEMAS.contains(safeLower)) {
            logger.error("event=bootstrap_datasource_blocked reason=expected_schema_forbidden schema={}", safe);
            throw new BootstrapDatasourceException(
                "Bootstrap bloqueado: '" + safe + "' no puede ser el schema esperado.");
        }
        if (!SCHEMA_FORMAT.matcher(candidate).matches()) {
            logger.error("event=bootstrap_datasource_blocked reason=expected_schema_invalid");
            throw new BootstrapDatasourceException(
                "Bootstrap bloqueado: " + EXPECTED_SCHEMA_PROPERTY
                    + " no es válida. Usa solo letras minúsculas ASCII, números y guion bajo (máximo 64).");
        }
        return candidate;
    }

    private static ConnectionFacts readConnectionFacts(DataSource dataSource) {
        if (dataSource == null) {
            return new ConnectionFacts(null, null);
        }
        try (Connection connection = dataSource.getConnection()) {
            String url = connection.getMetaData().getURL();
            String schema = connection.getCatalog();
            if (!StringUtils.hasText(schema)) {
                schema = readSchemaFallback(connection);
            }
            return new ConnectionFacts(url, schema);
        } catch (SQLException ex) {
            logger.error("event=bootstrap_datasource_blocked reason=connection_metadata_failed");
            throw new BootstrapDatasourceException(
                "No se pudo obtener el schema de la conexión JDBC. Bootstrap bloqueado.");
        }
    }

    /** Controladores con {@code databaseTerm=SCHEMA} informan el nombre en {@code getSchema()}. */
    private static String readSchemaFallback(Connection connection) {
        try {
            return connection.getSchema();
        } catch (SQLException | RuntimeException ex) {
            return null;
        }
    }

    /**
     * Reemplaza por '?' todo carácter fuera de {@code [A-Za-z0-9_]} (también espacios y Unicode)
     * y NO cambia mayúsculas. Se reemplaza antes de cualquier conversión de capitalización, así
     * U+212A (signo Kelvin) y similares nunca se vuelven ASCII válido. Conserva la capitalización
     * para que la comparación sea exacta. Evita inyección en logs y mensajes.
     */
    static String sanitize(String name) {
        if (!StringUtils.hasText(name)) {
            return null;
        }
        return NON_ASCII_NAME_CHARS.matcher(name).replaceAll("?");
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

    private record ConnectionFacts(String url, String schema) {
    }

    public static final class BootstrapDatasourceException extends RuntimeException {
        public BootstrapDatasourceException(String message) {
            super(message);
        }
    }
}
