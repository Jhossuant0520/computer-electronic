package com.ce.bootstrap.desktop.ui;

import java.util.Set;

import com.ce.bootstrap.desktop.lock.BootstrapProcessLock;
import com.ce.bootstrap.desktop.process.BootstrapLaunchException;
import com.ce.bootstrap.desktop.process.BootstrapProcessLauncher;
import com.ce.bootstrap.desktop.process.ProcessExecutionResult;

/** Textos operativos. No incluye stdout, stderr ni secretos. */
public final class InitPresentation {

    public static final String READY = "Motor preparado";
    public static final String VALIDATING = "Validando solicitud";
    public static final String RUNNING = "Inicializando sistema";
    public static final String CREATED = "Administrador creado";
    public static final String SKIPPED = "Inicialización omitida";
    public static final String FAILED = "Error de inicialización";
    public static final String TIMEOUT_MESSAGE =
        "El proceso superó el tiempo permitido. No se muestra el detalle técnico del backend.";
    public static final String GENERIC_START_ERROR =
        "No se pudo iniciar la inicialización. Revisa Java, el JAR y el archivo local.";

    private static final Set<String> SAFE_LAUNCH_ERRORS = Set.of(
        BootstrapProcessLauncher.MISSING_REQUEST,
        BootstrapProcessLauncher.MISSING_JAVA,
        BootstrapProcessLauncher.MISSING_JAR,
        BootstrapProcessLauncher.MISSING_CONFIG,
        BootstrapProcessLauncher.MISSING_WORKDIR,
        BootstrapProcessLauncher.INSTANCE_BUSY,
        BootstrapProcessLock.BUSY_MESSAGE,
        "Falta SystemRoot para iniciar Java en Windows.",
        "No se pudo reservar la inicialización en este equipo.");

    private InitPresentation() {
    }

    public record View(String title, String message, Tone tone) {
    }

    public enum Tone {
        READY,
        SUCCESS,
        ERROR
    }

    public static View of(ProcessExecutionResult result) {
        if (result == null) {
            return new View(FAILED, GENERIC_START_ERROR, Tone.ERROR);
        }
        if (BootstrapProcessLauncher.TIMEOUT_NOTE.equals(result.technicalNote())) {
            return new View(FAILED, TIMEOUT_MESSAGE, Tone.ERROR);
        }
        if (BootstrapProcessLauncher.START_NOTE.equals(result.technicalNote())) {
            return new View(FAILED,
                "No se pudo iniciar el proceso del backend. Comprueba Java y el JAR en la carpeta backend.",
                Tone.ERROR);
        }
        if (BootstrapProcessLauncher.INTERRUPT_NOTE.equals(result.technicalNote())) {
            return new View(FAILED, BootstrapProcessLauncher.INTERRUPT_NOTE, Tone.ERROR);
        }
        return switch (result.status()) {
            case CREATED -> new View(CREATED, result.safeMessage(), Tone.SUCCESS);
            case SKIPPED -> new View(SKIPPED, result.safeMessage(), Tone.SUCCESS);
            case FAILED -> new View(FAILED,
                "La inicialización no se completó. El asistente no muestra la salida del backend.",
                Tone.ERROR);
            case UNEXPECTED -> new View(FAILED, result.safeMessage(), Tone.ERROR);
        };
    }

    public static String messageFor(Throwable error) {
        Throwable cause = error;
        while (cause != null && cause.getCause() != null && cause.getCause() != cause) {
            if (cause instanceof BootstrapLaunchException) {
                break;
            }
            cause = cause.getCause();
        }
        if (cause instanceof BootstrapLaunchException && SAFE_LAUNCH_ERRORS.contains(cause.getMessage())) {
            return cause.getMessage();
        }
        return GENERIC_START_ERROR;
    }
}
