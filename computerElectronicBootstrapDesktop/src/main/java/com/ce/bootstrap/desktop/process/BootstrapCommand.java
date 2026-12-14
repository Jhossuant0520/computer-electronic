package com.ce.bootstrap.desktop.process;

import java.nio.file.Path;
import java.util.List;

/** Comando fijo del proceso hijo. No acepta otro perfil ni argumentos de credenciales. */
public final class BootstrapCommand {

    public static final String PROFILE = "bootstrap";
    public static final String PROFILE_ARGUMENT = "--spring.profiles.active=" + PROFILE;

    private BootstrapCommand() {
    }

    public static List<String> build(Path javaExecutable, Path backendJar) {
        return List.of(
            javaExecutable.toString(),
            "-jar",
            backendJar.toString(),
            PROFILE_ARGUMENT);
    }
}
