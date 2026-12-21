package com.ce.dbmigrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

import org.junit.jupiter.api.Test;

class PackagedMigrationsTest {

    @Test
    void copiedMigrationsMatchTheBackendByteForByteAndBySha256() throws Exception {
        Path sourceDir = backendFlyway();
        Path copiedDir = Path.of("target", "classes", "db", "flyway");
        for (String name : List.of(
            "V1__baseline_computer_electronic.sql",
            "V2__seed_required_roles.sql")) {
            byte[] source = Files.readAllBytes(sourceDir.resolve(name));
            byte[] copied = Files.readAllBytes(copiedDir.resolve(name));
            assertArrayEquals(source, copied, name);
            assertEquals(Hashes.sha256(source), Hashes.sha256(copied), name);
        }
        assertFalse(Files.exists(Path.of("target", "classes", "db", "migration")));

        Properties manifest = new Properties();
        try (var reader = Files.newBufferedReader(Path.of("target", "classes", "META-INF", "ce-db-migrations.properties"))) {
            manifest.load(reader);
        }
        assertEquals(
            Hashes.sha256(sourceDir.resolve("V1__baseline_computer_electronic.sql")),
            manifest.getProperty("V1__baseline_computer_electronic.sql").trim());
        assertEquals(
            Hashes.sha256(sourceDir.resolve("V2__seed_required_roles.sql")),
            manifest.getProperty("V2__seed_required_roles.sql").trim());

        try (var sqlFiles = Files.list(copiedDir)) {
            List<String> names = sqlFiles.map(path -> path.getFileName().toString()).sorted().toList();
            assertEquals(
                List.of("V1__baseline_computer_electronic.sql", "V2__seed_required_roles.sql"),
                names);
        }
        try (var historical = Files.list(Path.of(
            "..", "computerElectronicBackend", "src", "main", "resources", "db", "migration"))) {
            for (Path file : historical.toList()) {
                assertFalse(Files.exists(copiedDir.resolve(file.getFileName())), file.getFileName().toString());
            }
        }
    }

    private static Path backendFlyway() {
        return Path.of("..", "computerElectronicBackend", "src", "main", "resources", "db", "flyway")
            .toAbsolutePath()
            .normalize();
    }
}
