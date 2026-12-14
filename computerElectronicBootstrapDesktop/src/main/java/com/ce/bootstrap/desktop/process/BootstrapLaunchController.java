package com.ce.bootstrap.desktop.process;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Puente de Swing. Ejecuta el lanzamiento fuera del hilo de la interfaz.
 * <p>
 * El executor es de un solo hilo. El lanzador combina un candado de instancia con
 * un {@code FileLock} del sistema para cubrir dos ventanas. La autoridad final
 * sigue siendo el backend, que responde SKIPPED si el administrador ya existe.
 */
public final class BootstrapLaunchController implements InitSubmission {

    private final BootstrapProcessLauncher launcher;
    private final ExecutorService workers;

    public BootstrapLaunchController(BootstrapProcessLauncher launcher) {
        this.launcher = launcher;
        this.workers = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "bootstrap-desktop-launcher");
            thread.setDaemon(true);
            return thread;
        });
    }

    public boolean isBusy() {
        return launcher.isRunning();
    }

    public CompletableFuture<ProcessExecutionResult> submit(LaunchRequest request) {
        return CompletableFuture.supplyAsync(() -> launcher.launch(request), workers);
    }

    @Override
    public void close() {
        workers.shutdownNow();
    }
}
