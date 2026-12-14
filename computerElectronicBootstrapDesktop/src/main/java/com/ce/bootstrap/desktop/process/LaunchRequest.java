package com.ce.bootstrap.desktop.process;

import java.nio.file.Path;
import java.time.Duration;

/**
 * Datos de un lanzamiento. El perfil no es seleccionable: siempre es bootstrap.
 * La contraseña viaja como {@code char[]} y no debe registrarse.
 */
public record LaunchRequest(
        Path javaExecutable,
        Path backendJar,
        Path localConfigFile,
        Path workingDirectory,
        String username,
        String email,
        char[] password,
        boolean emailOwned,
        Duration timeout) {

    public LaunchRequest {
        if (timeout == null || timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("El tiempo de espera debe ser positivo.");
        }
    }
}
