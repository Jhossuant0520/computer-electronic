package com.ce.dbmigrate;

/** Fallo controlado. El mensaje no debe incluir URL, usuario ni contraseña. */
public final class RunnerFailure extends RuntimeException {

    private final int exitCode;

    public RunnerFailure(int exitCode, String message) {
        super(message);
        this.exitCode = exitCode;
    }

    public RunnerFailure(int exitCode, String message, Throwable cause) {
        super(message, cause);
        this.exitCode = exitCode;
    }

    public int exitCode() {
        return exitCode;
    }
}
