package com.ce.bootstrap.desktop.process;

/**
 * Resultado para la interfaz. {@code safeMessage} es el único texto operativo.
 * {@code technicalNote} lleva conteos y frases fijas, nunca stdout ni stderr.
 * {@code createdNewAdmin} solo es verdadero con exit 0.
 */
public record ProcessExecutionResult(
        int exitCode,
        BootstrapExitInterpreter.Status status,
        String safeMessage,
        String technicalNote,
        boolean createdNewAdmin) {

    public static ProcessExecutionResult of(int exitCode, String technicalNote) {
        BootstrapExitInterpreter.Interpretation interpreted = BootstrapExitInterpreter.interpret(exitCode);
        return new ProcessExecutionResult(
            exitCode,
            interpreted.status(),
            interpreted.safeMessage(),
            technicalNote,
            interpreted.createdNewAdmin());
    }
}
