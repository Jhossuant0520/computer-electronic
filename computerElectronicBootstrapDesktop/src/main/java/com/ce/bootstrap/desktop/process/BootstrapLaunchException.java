package com.ce.bootstrap.desktop.process;

/** Fallo previo al proceso o de control de concurrencia. El mensaje no incluye secretos. */
public class BootstrapLaunchException extends RuntimeException {

    public BootstrapLaunchException(String message) {
        super(message);
    }
}
