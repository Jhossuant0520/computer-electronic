package com.ce.dbmigrate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/**
 * Lo invoca la compilación. Compara las migraciones copiadas con las del backend
 * y escribe el manifiesto SHA-256. No abre una base de datos.
 */
public final class MigrationManifest {

    private static final List<String> NAMES = List.of(
        "V1__baseline_computer_electronic.sql",
        "V2__seed_required_roles.sql");

    private MigrationManifest() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 2) {
            throw new IllegalArgumentException("Uso: MigrationManifest <fuente> <directorio-de-clases>");
        }
        Path source = Path.of(args[0]);
        Path output = Path.of(args[1]);
        if (Files.isDirectory(output.resolve("db").resolve("migration"))) {
            throw new IllegalStateException("El ejecutor no debe incluir db/migration.");
        }
        Path copiedDir = output.resolve("db").resolve("flyway");
        StringBuilder manifest = new StringBuilder();
        for (String name : NAMES) {
            byte[] original = Files.readAllBytes(source.resolve(name));
            byte[] copied = Files.readAllBytes(copiedDir.resolve(name));
            if (!Arrays.equals(original, copied)) {
                throw new IllegalStateException("La copia de " + name + " no coincide byte a byte con la fuente.");
            }
            manifest.append(name).append('=').append(Hashes.sha256(original)).append('\n');
        }
        try (var listed = Files.list(copiedDir)) {
            List<String> present = listed.map(path -> path.getFileName().toString()).sorted().toList();
            if (!present.equals(NAMES)) {
                throw new IllegalStateException("db/flyway contiene migraciones distintas de V1 y V2: " + present);
            }
        }
        Path destination = output.resolve("META-INF").resolve("ce-db-migrations.properties");
        Files.createDirectories(destination.getParent());
        Files.writeString(destination, manifest.toString(), StandardCharsets.UTF_8);
    }
}
