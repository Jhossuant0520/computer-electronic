package com.ce.dbmigrate;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lee el archivo de instalación y resuelve la URL de la aplicación y el schema esperado. */
public final class InstallationConfig {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}]+)}");
    private static final int MAX_DEPTH = 8;

    private final String applicationUrl;
    private final String expectedSchema;

    private InstallationConfig(String applicationUrl, String expectedSchema) {
        this.applicationUrl = applicationUrl;
        this.expectedSchema = expectedSchema;
    }

    public String applicationUrl() {
        return applicationUrl;
    }

    public String expectedSchema() {
        return expectedSchema;
    }

    /**
     * {@code CE_CONFIG_FILE} si existe. Si no, {@code backend/application-local.properties}
     * bajo la raíz de la instalación. Con el JAR en {@code database/}, esa raíz es el
     * directorio padre. No usa una carpeta {@code config/} paralela.
     */
    public static Path resolveFile(EnvironmentVariables env) {
        String configured = env.get("CE_CONFIG_FILE");
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured.trim());
        }
        Path jarDirectory = runnableDirectory();
        if (jarDirectory != null
            && "database".equalsIgnoreCase(String.valueOf(jarDirectory.getFileName()))
            && jarDirectory.getParent() != null) {
            return jarDirectory.getParent().resolve("backend").resolve("application-local.properties");
        }
        return Path.of("backend", "application-local.properties");
    }

    private static Path runnableDirectory() {
        var source = InstallationConfig.class.getProtectionDomain().getCodeSource();
        if (source == null || source.getLocation() == null) {
            return null;
        }
        try {
            Path path = Path.of(source.getLocation().toURI()).toAbsolutePath().normalize();
            if (Files.isRegularFile(path)) {
                return path.getParent();
            }
            return path;
        } catch (java.net.URISyntaxException | RuntimeException ex) {
            return null;
        }
    }

    public static InstallationConfig load(Path file, EnvironmentVariables env, Redactor redactor) {
        if (file == null || !Files.isRegularFile(file)) {
            throw new RunnerFailure(
                ExitCode.CONFIG,
                "No se encontró el archivo de configuración de la instalación "
                    + "(CE_CONFIG_FILE o backend/application-local.properties).");
        }
        Properties properties = read(file);
        absorbLiteral(properties, redactor, "DB_PASSWORD");
        absorbLiteral(properties, redactor, "spring.datasource.password");
        absorbLiteral(properties, redactor, "CE_FLYWAY_PASSWORD");

        String springUrl = resolveValue(preferred(env, properties, "spring.datasource.url"), properties, env, 0);
        String dbUrl = resolveValue(preferred(env, properties, "DB_URL"), properties, env, 0);
        String applicationUrl = chooseApplicationUrl(springUrl, dbUrl);
        redactor.secret(applicationUrl);

        if (!properties.containsKey(SchemaContract.EXPECTED_SCHEMA_PROPERTY)) {
            throw new RunnerFailure(
                ExitCode.CONFIG,
                "Falta " + SchemaContract.EXPECTED_SCHEMA_PROPERTY
                    + ". Este ejecutor no aplica un schema por defecto.");
        }
        String expected = resolveValue(
            properties.getProperty(SchemaContract.EXPECTED_SCHEMA_PROPERTY),
            properties,
            env,
            0);
        expected = SchemaContract.requireExpected(expected);
        return new InstallationConfig(applicationUrl, expected);
    }

    private static String preferred(EnvironmentVariables env, Properties file, String key) {
        String fromEnv = env.get(key);
        if (hasText(fromEnv)) {
            return fromEnv;
        }
        return file.getProperty(key);
    }

    static String chooseApplicationUrl(String springUrl, String dbUrl) {
        boolean hasSpring = hasText(springUrl);
        boolean hasDb = hasText(dbUrl);
        if (!hasSpring && !hasDb) {
            throw new RunnerFailure(
                ExitCode.CONFIG,
                "Falta la URL de la aplicación (spring.datasource.url o DB_URL).");
        }
        if (hasSpring && hasDb) {
            JdbcEndpoint spring = JdbcEndpoint.parse(springUrl, JdbcEndpoint.Role.APPLICATION);
            JdbcEndpoint database = JdbcEndpoint.parse(dbUrl, JdbcEndpoint.Role.APPLICATION);
            if (!spring.sameTarget(database)) {
                throw new RunnerFailure(
                    ExitCode.CONFIG,
                    "spring.datasource.url y DB_URL no apuntan al mismo host, puerto y schema.");
            }
            return springUrl.trim();
        }
        return (hasSpring ? springUrl : dbUrl).trim();
    }

    private static Properties read(Path file) {
        try {
            byte[] bytes = Files.readAllBytes(file);
            int offset = 0;
            if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xEF
                && (bytes[1] & 0xFF) == 0xBB
                && (bytes[2] & 0xFF) == 0xBF) {
                offset = 3;
            }
            String text = new String(bytes, offset, bytes.length - offset, StandardCharsets.UTF_8);
            Properties properties = new Properties();
            properties.load(new StringReader(text));
            return properties;
        } catch (IOException ex) {
            throw new RunnerFailure(
                ExitCode.CONFIG,
                "No se pudo leer el archivo de configuración de la instalación.",
                ex);
        }
    }

    private static void absorbLiteral(Properties properties, Redactor redactor, String key) {
        String value = properties.getProperty(key);
        if (value != null && !value.contains("${")) {
            redactor.secret(value);
        }
    }

    static String resolveValue(String value, Properties file, EnvironmentVariables env, int depth) {
        if (value == null) {
            return null;
        }
        if (depth > MAX_DEPTH) {
            throw new RunnerFailure(ExitCode.CONFIG, "Hay una referencia circular en la configuración.");
        }
        Matcher matcher = PLACEHOLDER.matcher(value);
        StringBuilder resolved = new StringBuilder();
        while (matcher.find()) {
            String token = matcher.group(1);
            int colon = token.indexOf(':');
            String key = colon >= 0 ? token.substring(0, colon) : token;
            String fallback = colon >= 0 ? token.substring(colon + 1) : null;
            String found = env.get(key);
            if (!hasText(found)) {
                found = file.getProperty(key);
            }
            if (!hasText(found)) {
                found = fallback;
            }
            if (found == null) {
                throw new RunnerFailure(
                    ExitCode.CONFIG,
                    "No se pudo resolver un marcador de la configuración de instalación.");
            }
            matcher.appendReplacement(
                resolved,
                Matcher.quoteReplacement(resolveValue(found, file, env, depth + 1)));
        }
        matcher.appendTail(resolved);
        String text = resolved.toString().trim();
        return text.isEmpty() ? null : text;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
