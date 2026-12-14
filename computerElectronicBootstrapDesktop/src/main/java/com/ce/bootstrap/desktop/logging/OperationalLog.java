package com.ce.bootstrap.desktop.logging;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Registro operativo local. Solo escribe frases fijas y conteos.
 * No guarda contraseñas, JWT, entorno ni stdout/stderr crudos.
 */
public final class OperationalLog {

    public static final long DEFAULT_MAX_BYTES = 256 * 1024L;
    public static final int DEFAULT_RETAINED_ROTATIONS = 3;

    private static final DateTimeFormatter STAMP = DateTimeFormatter
        .ofPattern("yyyy-MM-dd HH:mm:ss")
        .withZone(ZoneId.systemDefault());

    private static final Pattern UNSAFE = Pattern.compile(
        "(?i).*(password|passwd|secret|token|jwt|BOOTSTRAP_ADMIN_PASSWORD|DB_PASSWORD|MAIL_PASSWORD).*");

    private final Path logFile;
    private final long maxBytes;
    private final int retainedRotations;
    private final Object monitor = new Object();

    public OperationalLog(Path logFile) {
        this(logFile, DEFAULT_MAX_BYTES, DEFAULT_RETAINED_ROTATIONS);
    }

    public OperationalLog(Path logFile, long maxBytes, int retainedRotations) {
        this.logFile = Objects.requireNonNull(logFile, "logFile");
        if (maxBytes < 1024L) {
            throw new IllegalArgumentException("El tamaño máximo del log debe ser al menos 1 KiB.");
        }
        if (retainedRotations < 1) {
            throw new IllegalArgumentException("Debe conservarse al menos una rotación.");
        }
        this.maxBytes = maxBytes;
        this.retainedRotations = retainedRotations;
    }

    public Path logFile() {
        return logFile;
    }

    public void info(String event, String detail) {
        write("INFO", event, detail);
    }

    public void warn(String event, String detail) {
        write("WARN", event, detail);
    }

    public void error(String event, String detail) {
        write("ERROR", event, detail);
    }

    public void launchStarted() {
        info("launch_start", "perfil=bootstrap");
    }

    public void launchFinished(int exitCode, String status, Duration elapsed, String technicalNote) {
        String detail = "exit=" + exitCode
            + "; status=" + sanitize(status)
            + "; durationMs=" + elapsed.toMillis()
            + "; note=" + sanitize(technicalNote);
        if ("FAILED".equalsIgnoreCase(status) || "UNEXPECTED".equalsIgnoreCase(status)) {
            error("launch_done", detail);
        } else {
            info("launch_done", detail);
        }
    }

    public void launchRejected(String reason) {
        warn("launch_rejected", sanitize(reason));
    }

    public static String sanitize(String value) {
        if (value == null || value.isBlank()) {
            return "-";
        }
        String compact = value.replace('\r', ' ').replace('\n', ' ').trim();
        if (UNSAFE.matcher(compact).matches()) {
            return "[redactado]";
        }
        if (compact.length() > 240) {
            return compact.substring(0, 240);
        }
        return compact;
    }

    private void write(String level, String event, String detail) {
        String line = STAMP.format(Instant.now())
            + " level=" + level
            + " event=" + sanitize(event)
            + " detail=" + sanitize(detail)
            + System.lineSeparator();
        synchronized (monitor) {
            try {
                Files.createDirectories(logFile.getParent());
                rotateIfNeeded();
                Files.writeString(
                    logFile,
                    line,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE,
                    StandardOpenOption.APPEND);
            } catch (IOException ex) {
                // El asistente sigue; el log no debe tumbar la inicialización.
            }
        }
    }

    void rotateIfNeeded() throws IOException {
        if (!Files.isRegularFile(logFile) || Files.size(logFile) < maxBytes) {
            return;
        }
        Path oldest = rotationPath(retainedRotations);
        Files.deleteIfExists(oldest);
        for (int index = retainedRotations - 1; index >= 1; index--) {
            Path current = rotationPath(index);
            if (Files.isRegularFile(current)) {
                Files.move(current, rotationPath(index + 1));
            }
        }
        Files.move(logFile, rotationPath(1));
    }

    Path rotationPath(int index) {
        String name = logFile.getFileName().toString() + "." + index;
        return logFile.resolveSibling(name);
    }

    static String safeToken(String value) {
        return sanitize(value).toLowerCase(Locale.ROOT);
    }
}
