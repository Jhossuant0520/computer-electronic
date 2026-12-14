package com.ce.bootstrap.desktop.config;

import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

/**
 * Rutas del asistente relativas a una instalación, no a una carpeta personal.
 * <p>
 * Orden de búsqueda del directorio base:
 * <ol>
 *   <li>{@code -Dce.bootstrap.home}</li>
 *   <li>{@code CE_BOOTSTRAP_HOME}</li>
 *   <li>carpeta del JAR del asistente</li>
 *   <li>directorio de trabajo actual</li>
 * </ol>
 * Bajo esa base se espera {@code backend/} con el JAR y el archivo local.
 */
public final class DesktopPaths {

    public static final String STAGE = "D3.1";
    public static final String ENGINE_STATUS = "Motor preparado";
    public static final String ENGINE_HINT =
        "Este escritorio no abre MariaDB. La conexión la realiza el backend.";
    public static final String HOME_PROPERTY = "ce.bootstrap.home";
    public static final String HOME_ENV = "CE_BOOTSTRAP_HOME";
    public static final String BACKEND_DIR = "backend";
    public static final String BACKEND_JAR_NAME = "computer-electronic-0.0.1-SNAPSHOT.jar";
    public static final String LOCAL_CONFIG_NAME = "application-local.properties";
    public static final String LOG_DIR = "logs";
    public static final String LOG_FILE_NAME = "bootstrap-desktop.log";
    public static final String RUNTIME_DIR = "runtime";
    public static final String LOCK_FILE_NAME = "bootstrap-desktop.lock";
    public static final Duration LAUNCH_TIMEOUT = Duration.ofMinutes(3);

    private DesktopPaths() {
    }

    public static Path installHome() {
        Path fromProperty = readableDirectory(System.getProperty(HOME_PROPERTY));
        if (fromProperty != null) {
            return fromProperty;
        }
        Path fromEnv = readableDirectory(System.getenv(HOME_ENV));
        if (fromEnv != null) {
            return fromEnv;
        }
        Path fromJar = jarDirectory();
        if (fromJar != null) {
            return fromJar;
        }
        return Path.of("").toAbsolutePath().normalize();
    }

    public static Path workingDirectory() {
        Path backend = installHome().resolve(BACKEND_DIR);
        if (Files.isDirectory(backend)) {
            return backend;
        }
        return installHome();
    }

    public static Path backendJar() {
        Path preferred = workingDirectory().resolve(BACKEND_JAR_NAME);
        if (Files.isRegularFile(preferred)) {
            return preferred;
        }
        Path nested = installHome().resolve(BACKEND_DIR).resolve(BACKEND_JAR_NAME);
        if (Files.isRegularFile(nested)) {
            return nested;
        }
        return preferred;
    }

    public static Path localConfigFile() {
        Path preferred = workingDirectory().resolve(LOCAL_CONFIG_NAME);
        if (Files.isRegularFile(preferred)) {
            return preferred;
        }
        Path nested = installHome().resolve(BACKEND_DIR).resolve(LOCAL_CONFIG_NAME);
        if (Files.isRegularFile(nested)) {
            return nested;
        }
        return preferred;
    }

    public static Path javaExecutable() {
        Path home = Path.of(System.getProperty("java.home"), "bin");
        Path exe = home.resolve("java.exe");
        if (Files.isRegularFile(exe)) {
            return exe;
        }
        Path unix = home.resolve("java");
        if (Files.isRegularFile(unix)) {
            return unix;
        }
        return exe;
    }

    public static Path logFile() {
        return installHome().resolve(LOG_DIR).resolve(LOG_FILE_NAME);
    }

    public static Path processLockFile() {
        String localAppData = System.getenv("LOCALAPPDATA");
        if (localAppData != null && !localAppData.isBlank()) {
            return Path.of(localAppData, "ComputerElectronic", LOCK_FILE_NAME);
        }
        return installHome().resolve(RUNTIME_DIR).resolve(LOCK_FILE_NAME);
    }

    public static Path jarDirectory() {
        try {
            URL location = DesktopPaths.class.getProtectionDomain().getCodeSource().getLocation();
            if (location == null) {
                return null;
            }
            Path path = Path.of(URI.create(location.toURI().toString())).toAbsolutePath().normalize();
            if (Files.isRegularFile(path)) {
                return path.getParent();
            }
            if (Files.isDirectory(path)) {
                // Ejecución desde target/classes en desarrollo: subir al módulo.
                if ("classes".equalsIgnoreCase(path.getFileName().toString())
                        && path.getParent() != null
                        && "target".equalsIgnoreCase(path.getParent().getFileName().toString())) {
                    return path.getParent().getParent();
                }
                return path;
            }
        } catch (Exception ex) {
            return null;
        }
        return null;
    }

    private static Path readableDirectory(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        Path path = Path.of(raw).toAbsolutePath().normalize();
        return Files.isDirectory(path) ? path : null;
    }
}
