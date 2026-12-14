package com.ce.bootstrap.desktop.process;

/** Traduce el código de salida del perfil bootstrap. SKIPPED no crea un usuario nuevo. */
public final class BootstrapExitInterpreter {

    public enum Status {
        CREATED,
        SKIPPED,
        FAILED,
        UNEXPECTED
    }

    public record Interpretation(Status status, String safeMessage, boolean createdNewAdmin) {
    }

    private BootstrapExitInterpreter() {
    }

    public static Interpretation interpret(int exitCode) {
        return switch (exitCode) {
            case 0 -> new Interpretation(
                Status.CREATED,
                "El proceso informó que el administrador fue creado.",
                true);
            case 2 -> new Interpretation(
                Status.SKIPPED,
                "Ya existía un administrador. No se creó otro usuario.",
                false);
            case 1 -> new Interpretation(
                Status.FAILED,
                "La inicialización no se completó.",
                false);
            default -> new Interpretation(
                Status.UNEXPECTED,
                "El proceso terminó con un código no esperado.",
                false);
        };
    }
}
