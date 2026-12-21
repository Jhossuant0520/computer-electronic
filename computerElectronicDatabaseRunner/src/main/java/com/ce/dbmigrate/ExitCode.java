package com.ce.dbmigrate;

/** Códigos de salida del ejecutor. No reutiliza 1 ni 2 del bootstrap de escritorio. */
public final class ExitCode {

    public static final int OK = 0;
    public static final int CONFIG = 10;
    public static final int CONNECTION = 11;
    public static final int VALIDATION = 20;
    public static final int MIGRATION = 30;
    public static final int UNEXPECTED = 70;

    private ExitCode() {
    }
}
