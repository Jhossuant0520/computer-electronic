package com.ce.bootstrap.desktop.logging;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OperationalLogTest {

    @Test
    void sanitizesSecretsAndWritesOperationalEvents(@TempDir Path dir) throws Exception {
        Path logFile = dir.resolve("logs").resolve("bootstrap-desktop.log");
        OperationalLog log = new OperationalLog(logFile, 4_096, 2);

        log.launchStarted();
        log.launchFinished(0, "CREATED", Duration.ofMillis(120), "perfil=bootstrap; stdoutLineas=2");
        log.launchRejected("BOOTSTRAP_ADMIN_PASSWORD=valor-oculto");
        log.info("raw", "jwt_secret: abc");

        String content = Files.readString(logFile, StandardCharsets.UTF_8);
        assertTrue(content.contains("event=launch_start"));
        assertTrue(content.contains("status=CREATED"));
        assertTrue(content.contains("durationMs=120"));
        assertTrue(content.contains("[redactado]"));
        assertFalse(content.contains("valor-oculto"));
        assertFalse(content.contains("jwt_secret: abc"));
        assertFalse(content.toLowerCase().contains("password="));
    }

    @Test
    void rotatesWhenTheFileExceedsTheLimit(@TempDir Path dir) throws Exception {
        Path logFile = dir.resolve("logs").resolve("bootstrap-desktop.log");
        OperationalLog log = new OperationalLog(logFile, 1_200, 2);

        for (int i = 0; i < 40; i++) {
            log.info("fill", "linea-de-relleno-" + i + "-" + "x".repeat(40));
        }

        assertTrue(Files.isRegularFile(logFile));
        assertTrue(Files.isRegularFile(log.rotationPath(1)));
        assertTrue(Files.size(logFile) < 4_000);
        String current = Files.readString(logFile, StandardCharsets.UTF_8);
        assertTrue(current.contains("event=fill"));
        assertFalse(current.contains("password"));
    }
}
