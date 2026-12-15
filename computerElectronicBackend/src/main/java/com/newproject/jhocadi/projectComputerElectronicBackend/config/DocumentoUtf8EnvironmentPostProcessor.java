package com.newproject.jhocadi.projectComputerElectronicBackend.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.util.StringUtils;

/**
 * Lee {@code app.company.*} y {@code app.software.*} como UTF-8 sin saltarse
 * la precedencia de Spring Boot.
 * <p>
 * Los {@code .properties} del classpath los carga Spring como ISO-8859-1. Este
 * post-procesador vuelve a leer esas claves en UTF-8 y, si existe, el mismo
 * archivo {@code file:} de {@code spring.config.import} ({@code CE_CONFIG_FILE}
 * o {@code ./application-local.properties}).
 * <p>
 * Orden de búsqueda, de mayor a menor prioridad: argumentos, propiedades del
 * sistema, variables de entorno, archivo externo UTF-8, classpath UTF-8,
 * resto de {@code application*.properties}. No usa {@code addFirst}.
 * <p>
 * Spring Boot 3.5.16 carga estos post-procesadores desde
 * {@code META-INF/spring.factories}. El archivo de una clase por línea no
 * entra en ese cargador. Este corre al final, cuando la config data ya está
 * en el entorno.
 */
public class DocumentoUtf8EnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    public static final String EXTERNAL_SOURCE = "appDocumentoUtf8External";
    public static final String CLASSPATH_SOURCE = "appDocumentoUtf8Classpath";

    private static final String COMPANY_PREFIX = "app.company.";
    private static final String SOFTWARE_PREFIX = "app.software.";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Map<String, Object> classpathKeys = loadClasspath(environment);
        Map<String, Object> externalKeys = loadExternal(environment);
        if (classpathKeys.isEmpty() && externalKeys.isEmpty()) {
            return;
        }

        MutablePropertySources sources = environment.getPropertySources();
        String anchor = anchorBelowOverrides(sources);
        if (anchor == null) {
            throw new IllegalStateException(
                "No se insertan app.company.* / app.software.* UTF-8: faltan commandLineArgs, "
                    + "systemProperties y systemEnvironment. No se usa addFirst.");
        }
        if (!classpathKeys.isEmpty() && !sources.contains(CLASSPATH_SOURCE)) {
            sources.addAfter(anchor, new MapPropertySource(CLASSPATH_SOURCE, classpathKeys));
        }
        if (!externalKeys.isEmpty() && !sources.contains(EXTERNAL_SOURCE)) {
            sources.addAfter(anchor, new MapPropertySource(EXTERNAL_SOURCE, externalKeys));
        }
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    /**
     * Ancla justo debajo de la cual pueden ir los archivos. Las fuentes más
     * prioritarias quedan por encima.
     */
    static String anchorBelowOverrides(MutablePropertySources sources) {
        if (sources.contains("systemEnvironment")) {
            return "systemEnvironment";
        }
        if (sources.contains("systemProperties")) {
            return "systemProperties";
        }
        if (sources.contains("commandLineArgs")) {
            return "commandLineArgs";
        }
        return null;
    }

    private static Map<String, Object> loadClasspath(ConfigurableEnvironment environment) {
        ClassLoader loader = DocumentoUtf8EnvironmentPostProcessor.class.getClassLoader();
        Map<String, Object> keys = new LinkedHashMap<>();
        merge(keys, loadResource(new ClassPathResource("application.properties", loader)));
        for (String profile : environment.getActiveProfiles()) {
            if (!StringUtils.hasText(profile)) {
                continue;
            }
            merge(keys, loadResource(new ClassPathResource("application-" + profile + ".properties", loader)));
        }
        return keys;
    }

    private static Map<String, Object> loadExternal(ConfigurableEnvironment environment) {
        Map<String, Object> keys = new LinkedHashMap<>();
        Set<Path> seen = new LinkedHashSet<>();
        for (Path path : externalPaths(environment)) {
            Path normalized = path.toAbsolutePath().normalize();
            if (!seen.add(normalized)) {
                continue;
            }
            if (!Files.isRegularFile(normalized)) {
                continue;
            }
            merge(keys, loadFile(normalized));
        }
        return keys;
    }

    /**
     * Archivos {@code file:} que Spring ya importó, del menos prioritario al
     * más prioritario, y el {@code spring.config.import} efectivo si aún no
     * está en esa lista. Sin archivos, el fallback {@code CE_CONFIG_FILE} o
     * {@code ./application-local.properties}.
     */
    static List<Path> externalPaths(ConfigurableEnvironment environment) {
        LinkedHashSet<Path> ordered = new LinkedHashSet<>();
        List<PropertySource<?>> sources = new ArrayList<>();
        environment.getPropertySources().forEach(sources::add);
        java.util.Collections.reverse(sources);
        for (PropertySource<?> source : sources) {
            addPath(ordered, pathFromConfigResourceName(source.getName()));
        }
        String raw = environment.getProperty("spring.config.import");
        if (StringUtils.hasText(raw)) {
            String resolved = environment.resolvePlaceholders(raw);
            for (String location : fileLocations(resolved)) {
                addPath(ordered, Path.of(location));
            }
        }
        if (ordered.isEmpty()) {
            addPath(ordered, fallbackPath(environment));
        }
        return new ArrayList<>(ordered);
    }

    private static void addPath(Set<Path> paths, Path path) {
        if (path != null) {
            paths.add(path);
        }
    }

    /**
     * Extrae la ruta de un origen {@code Config resource 'file [ruta]' via location '...'}.
     */
    static Path pathFromConfigResourceName(String name) {
        if (!StringUtils.hasText(name)) {
            return null;
        }
        String marker = "Config resource 'file [";
        int start = name.indexOf(marker);
        if (start < 0) {
            return null;
        }
        start += marker.length();
        int end = name.indexOf("]'", start);
        if (end < 0) {
            return null;
        }
        String location = name.substring(start, end).trim();
        if (!StringUtils.hasText(location)) {
            return null;
        }
        try {
            return Path.of(location);
        } catch (java.nio.file.InvalidPathException ex) {
            throw new IllegalStateException(
                "No se pudo leer la configuración empresarial UTF-8: ruta no válida en " + name, ex);
        }
    }

    private static Path fallbackPath(ConfigurableEnvironment environment) {
        String configured = environment.getProperty("CE_CONFIG_FILE");
        if (!StringUtils.hasText(configured)) {
            configured = System.getenv("CE_CONFIG_FILE");
        }
        if (!StringUtils.hasText(configured)) {
            configured = "./application-local.properties";
        }
        return Path.of(configured);
    }

    static List<String> fileLocations(String importValue) {
        List<String> locations = new ArrayList<>();
        if (!StringUtils.hasText(importValue)) {
            return locations;
        }
        for (String part : importValue.split(",")) {
            String token = part.trim();
            if (token.startsWith("optional:")) {
                token = token.substring("optional:".length()).trim();
            }
            if (token.startsWith("file:")) {
                token = token.substring("file:".length());
            } else {
                continue;
            }
            int attribute = token.indexOf('[');
            if (attribute >= 0) {
                token = token.substring(0, attribute);
            }
            token = token.trim();
            if (StringUtils.hasText(token)) {
                locations.add(token);
            }
        }
        return locations;
    }

    private static Map<String, Object> loadResource(Resource resource) {
        if (resource == null || !resource.exists()) {
            return Map.of();
        }
        try (InputStream in = resource.getInputStream()) {
            return loadCompanyKeys(in);
        } catch (IOException | IllegalArgumentException ex) {
            throw new IllegalStateException(
                "No se pudo leer la configuración empresarial UTF-8 de " + resource, ex);
        }
    }

    static Map<String, Object> loadFile(Path path) {
        try (InputStream in = Files.newInputStream(path)) {
            return loadCompanyKeys(in);
        } catch (IOException | IllegalArgumentException ex) {
            throw new IllegalStateException(
                "No se pudo leer la configuración empresarial UTF-8: " + path, ex);
        }
    }

    private static Map<String, Object> loadCompanyKeys(InputStream in) throws IOException {
        Properties properties = new Properties();
        try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        Map<String, Object> keys = new LinkedHashMap<>();
        for (String name : properties.stringPropertyNames()) {
            if (name.startsWith(COMPANY_PREFIX) || name.startsWith(SOFTWARE_PREFIX)) {
                keys.put(name, properties.getProperty(name));
            }
        }
        return keys;
    }

    private static void merge(Map<String, Object> target, Map<String, Object> extra) {
        target.putAll(extra);
    }
}
