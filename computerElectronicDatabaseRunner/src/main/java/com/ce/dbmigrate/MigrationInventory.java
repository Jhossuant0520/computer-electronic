package com.ce.dbmigrate;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Inventario local de V1 y V2. No abre JDBC. */
public final class MigrationInventory {

    public static final String MANIFEST = "META-INF/ce-db-migrations.properties";
    private static final Pattern VERSION = Pattern.compile("^V(\\d+)__.+\\.sql$");

    private MigrationInventory() {
    }

    public static void report(ConsoleOutput console) {
        ClassLoader loader = MigrationInventory.class.getClassLoader();
        Properties manifest = readManifest(loader);
        List<String> packaged = discoverSqlFiles();
        List<String> declared = manifest.stringPropertyNames().stream()
            .filter(name -> name.endsWith(".sql"))
            .sorted()
            .toList();
        if (!declared.equals(packaged)) {
            throw new RunnerFailure(
                ExitCode.VALIDATION,
                "Las migraciones empaquetadas no coinciden con el manifiesto.");
        }
        console.info("event=db_migrate_info comando=info conexion=no");
        console.info("migraciones=" + packaged.size());
        for (String name : packaged) {
            byte[] bytes = readResource(loader, "db/flyway/" + name);
            String hash = Hashes.sha256(bytes);
            String expected = manifest.getProperty(name);
            if (expected == null || !hash.equalsIgnoreCase(expected.trim())) {
                throw new RunnerFailure(ExitCode.VALIDATION, "SHA-256 distinto para " + name + ".");
            }
            console.info(
                "migracion version=" + versionOf(name)
                    + " archivo=" + name
                    + " sha256=" + hash
                    + " bytes=" + bytes.length);
        }
        console.info("integridad=correcta");
    }

    private static String versionOf(String filename) {
        Matcher matcher = VERSION.matcher(filename);
        return matcher.matches() ? matcher.group(1) : filename;
    }

    private static Properties readManifest(ClassLoader loader) {
        try (InputStream input = loader.getResourceAsStream(MANIFEST)) {
            if (input == null) {
                throw new RunnerFailure(
                    ExitCode.UNEXPECTED,
                    "Falta el manifiesto de migraciones del ejecutor.");
            }
            Properties properties = new Properties();
            properties.load(new InputStreamReader(input, StandardCharsets.UTF_8));
            return properties;
        } catch (IOException ex) {
            throw new RunnerFailure(ExitCode.UNEXPECTED, "No se pudo leer el manifiesto de migraciones.", ex);
        }
    }

    private static byte[] readResource(ClassLoader loader, String name) {
        try (InputStream input = loader.getResourceAsStream(name)) {
            if (input == null) {
                throw new RunnerFailure(ExitCode.VALIDATION, "Falta la migración empaquetada " + name + ".");
            }
            return input.readAllBytes();
        } catch (IOException ex) {
            throw new RunnerFailure(ExitCode.UNEXPECTED, "No se pudo leer una migración empaquetada.", ex);
        }
    }

    static List<String> discoverSqlFiles() {
        var source = MigrationInventory.class.getProtectionDomain().getCodeSource();
        if (source == null || source.getLocation() == null) {
            throw new RunnerFailure(ExitCode.UNEXPECTED, "No se pudo localizar el paquete del ejecutor.");
        }
        try {
            Path root = Path.of(source.getLocation().toURI());
            if (Files.isDirectory(root)) {
                return discoverDirectory(root);
            }
            return discoverZip(root);
        } catch (URISyntaxException | IOException ex) {
            throw new RunnerFailure(ExitCode.UNEXPECTED, "No se pudo inspeccionar las migraciones empaquetadas.", ex);
        }
    }

    private static List<String> discoverDirectory(Path root) throws IOException {
        List<String> names = new ArrayList<>();
        try (var walk = Files.walk(root)) {
            for (Path file : walk.filter(Files::isRegularFile).toList()) {
                String relative = root.relativize(file).toString().replace('\\', '/');
                consider(relative, names);
            }
        }
        Collections.sort(names);
        return List.copyOf(names);
    }

    private static List<String> discoverZip(Path jar) throws IOException {
        List<String> names = new ArrayList<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                consider(entries.nextElement().getName(), names);
            }
        }
        Collections.sort(names);
        return List.copyOf(names);
    }

    private static void consider(String relative, List<String> names) {
        String normalized = relative.replace('\\', '/');
        if (normalized.startsWith("db/migration/") || normalized.contains("/db/migration/")) {
            throw new RunnerFailure(
                ExitCode.VALIDATION,
                "El paquete incluye migraciones históricas de db/migration.");
        }
        if (!normalized.endsWith(".sql")) {
            return;
        }
        if (!normalized.startsWith("db/flyway/")) {
            throw new RunnerFailure(
                ExitCode.VALIDATION,
                "El paquete incluye una migración fuera de db/flyway.");
        }
        names.add(normalized.substring("db/flyway/".length()));
    }
}
