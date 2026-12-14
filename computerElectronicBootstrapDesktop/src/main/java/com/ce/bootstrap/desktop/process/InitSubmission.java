package com.ce.bootstrap.desktop.process;

import java.util.concurrent.CompletableFuture;

/**
 * Envío de una inicialización fuera del hilo de Swing.
 * La implementación de producción es {@link BootstrapLaunchController}.
 */
public interface InitSubmission extends AutoCloseable {

    boolean isBusy();

    CompletableFuture<ProcessExecutionResult> submit(LaunchRequest request);

    @Override
    void close();
}
