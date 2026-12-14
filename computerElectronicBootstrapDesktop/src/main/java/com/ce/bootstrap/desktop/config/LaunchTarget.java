package com.ce.bootstrap.desktop.config;

import java.nio.file.Path;
import java.time.Duration;

import com.ce.bootstrap.desktop.process.LaunchRequest;

/** Rutas y plazo con los que el botón arma la solicitud real. */
public final class LaunchTarget {

    private final Path javaExecutable;
    private final Path backendJar;
    private final Path localConfigFile;
    private final Path workingDirectory;
    private final Duration timeout;

    public LaunchTarget(
            Path javaExecutable,
            Path backendJar,
            Path localConfigFile,
            Path workingDirectory,
            Duration timeout) {
        this.javaExecutable = javaExecutable;
        this.backendJar = backendJar;
        this.localConfigFile = localConfigFile;
        this.workingDirectory = workingDirectory;
        this.timeout = timeout;
    }

    public static LaunchTarget production() {
        return new LaunchTarget(
            DesktopPaths.javaExecutable(),
            DesktopPaths.backendJar(),
            DesktopPaths.localConfigFile(),
            DesktopPaths.workingDirectory(),
            DesktopPaths.LAUNCH_TIMEOUT);
    }

    /** Monta un árbol de instalación bajo {@code home} para pruebas o empaquetado. */
    public static LaunchTarget fromInstallHome(Path home) {
        Path backend = home.resolve(DesktopPaths.BACKEND_DIR);
        return new LaunchTarget(
            DesktopPaths.javaExecutable(),
            backend.resolve(DesktopPaths.BACKEND_JAR_NAME),
            backend.resolve(DesktopPaths.LOCAL_CONFIG_NAME),
            backend,
            DesktopPaths.LAUNCH_TIMEOUT);
    }

    public LaunchRequest request(String username, String email, char[] password, boolean emailOwned) {
        return new LaunchRequest(
            javaExecutable,
            backendJar,
            localConfigFile,
            workingDirectory,
            username,
            email,
            password,
            emailOwned,
            timeout);
    }

    public Path javaExecutable() {
        return javaExecutable;
    }

    public Path backendJar() {
        return backendJar;
    }

    public Path localConfigFile() {
        return localConfigFile;
    }

    public Path workingDirectory() {
        return workingDirectory;
    }

    public Duration timeout() {
        return timeout;
    }
}
