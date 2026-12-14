package com.ce.bootstrap.desktop.process;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import com.ce.bootstrap.desktop.config.DesktopPaths;
import com.ce.bootstrap.desktop.lock.BootstrapProcessLock;
import com.ce.bootstrap.desktop.logging.OperationalLog;

/**
 * Lanza el perfil bootstrap en un proceso hijo. {@code launch} bloquea; la
 * interfaz debe llamarlo fuera del hilo de Swing.
 * <p>
 * El {@link AtomicBoolean} evita un segundo arranque en la misma ventana. El
 * {@link BootstrapProcessLock} evita dos procesos del asistente a la vez. Si el
 * administrador ya existe, el backend responde SKIPPED.
 */
public final class BootstrapProcessLauncher {

    public static final String TIMEOUT_NOTE = "El proceso excedió el tiempo de espera.";
    public static final String START_NOTE = "No se pudo iniciar el proceso del backend.";
    public static final String INTERRUPT_NOTE = "La espera del proceso fue interrumpida.";
    public static final String MISSING_REQUEST = "Falta la configuración de lanzamiento.";
    public static final String MISSING_JAVA =
        "No se encontró Java en esta instalación. Instala Java 21 o ejecuta el asistente con un JRE válido.";
    public static final String MISSING_JAR =
        "No se encontró el JAR del backend. Colócalo en la carpeta backend junto al asistente.";
    public static final String MISSING_CONFIG =
        "No se encontró application-local.properties. Colócalo en la carpeta backend junto al JAR.";
    public static final String MISSING_WORKDIR =
        "No se encontró el directorio de trabajo del backend.";
    public static final String INSTANCE_BUSY =
        "Ya hay una inicialización en curso en esta ventana.";

    private static final Duration READER_BUDGET = Duration.ofSeconds(2);
    private static final Duration DESTROY_BUDGET = Duration.ofSeconds(2);

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final Supplier<BootstrapProcessLock> lockFactory;
    private final OperationalLog log;

    public BootstrapProcessLauncher() {
        this(
            () -> new BootstrapProcessLock(DesktopPaths.processLockFile()),
            new OperationalLog(DesktopPaths.logFile()));
    }

    public BootstrapProcessLauncher(Supplier<BootstrapProcessLock> lockFactory, OperationalLog log) {
        this.lockFactory = lockFactory;
        this.log = log;
    }

    public boolean isRunning() {
        return running.get();
    }

    public OperationalLog log() {
        return log;
    }

    public ProcessExecutionResult launch(LaunchRequest request) {
        validate(request);
        return execute(request, BootstrapCommand.build(request.javaExecutable(), request.backendJar()));
    }

    /**
     * Punto de prueba: ejecuta un comando controlado sin el JAR del backend.
     */
    ProcessExecutionResult execute(LaunchRequest request, List<String> command) {
        return execute(request, command, null, false);
    }

    /**
     * @param environmentOverlay variables que simulan un padre contaminado; se aplican antes de aislar
     * @param replaceInherited si es verdadero, se descarta el entorno real antes de aplicar el overlay
     */
    ProcessExecutionResult execute(
            LaunchRequest request,
            List<String> command,
            Map<String, String> environmentOverlay,
            boolean replaceInherited) {
        if (!running.compareAndSet(false, true)) {
            log.launchRejected(INSTANCE_BUSY);
            throw new BootstrapLaunchException(INSTANCE_BUSY);
        }
        BootstrapProcessLock processLock = lockFactory.get();
        Instant started = Instant.now();
        try {
            processLock.acquire();
        } catch (BootstrapLaunchException ex) {
            running.set(false);
            log.launchRejected(ex.getMessage());
            throw ex;
        }
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(request.workingDirectory().toFile());
        Process process = null;
        ProcessOutputReader.Reading reading = null;
        try {
            log.launchStarted();
            prepareEnvironment(builder, request, environmentOverlay, replaceInherited);
            process = builder.start();
            closeQuietly(process.getOutputStream());
            reading = ProcessOutputReader.start(process);
            boolean finished = process.waitFor(request.timeout().toMillis(), TimeUnit.MILLISECONDS);
            if (!finished) {
                terminate(process, reading);
                reading = null;
                ProcessExecutionResult timedOut = ProcessExecutionResult.of(1, TIMEOUT_NOTE);
                log.launchFinished(1, timedOut.status().name(), elapsed(started), TIMEOUT_NOTE);
                return timedOut;
            }
            ProcessOutputReader.SafeOutput output = reading.await(READER_BUDGET);
            reading = null;
            closeStreams(process);
            ProcessExecutionResult result = ProcessExecutionResult.of(process.exitValue(), technicalNote(output));
            log.launchFinished(result.exitCode(), result.status().name(), elapsed(started), result.technicalNote());
            return result;
        } catch (IOException ex) {
            terminate(process, reading);
            reading = null;
            ProcessExecutionResult failed = ProcessExecutionResult.of(1, START_NOTE);
            log.launchFinished(1, failed.status().name(), elapsed(started), START_NOTE);
            return failed;
        } catch (InterruptedException ex) {
            terminate(process, reading);
            reading = null;
            Thread.currentThread().interrupt();
            ProcessExecutionResult interrupted = ProcessExecutionResult.of(1, INTERRUPT_NOTE);
            log.launchFinished(1, interrupted.status().name(), elapsed(started), INTERRUPT_NOTE);
            return interrupted;
        } finally {
            if (reading != null) {
                reading.close();
            }
            ProcessEnvironmentFactory.scrub(builder.environment());
            processLock.close();
            running.set(false);
        }
    }

    private static Duration elapsed(Instant started) {
        return Duration.between(started, Instant.now());
    }

    private static void prepareEnvironment(
            ProcessBuilder builder,
            LaunchRequest request,
            Map<String, String> environmentOverlay,
            boolean replaceInherited) {
        Map<String, String> environment = builder.environment();
        if (replaceInherited) {
            environment.clear();
        }
        if (environmentOverlay != null) {
            for (Map.Entry<String, String> entry : environmentOverlay.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    environment.put(entry.getKey(), entry.getValue());
                }
            }
        }
        ProcessEnvironmentFactory.isolate(environment, request);
    }

    private static void terminate(Process process, ProcessOutputReader.Reading reading) {
        if (process != null && process.isAlive()) {
            process.destroyForcibly();
            try {
                process.waitFor(DESTROY_BUDGET.toMillis(), TimeUnit.MILLISECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
        if (reading != null) {
            reading.await(READER_BUDGET);
        }
        closeStreams(process);
    }

    static String technicalNote(ProcessOutputReader.SafeOutput output) {
        return "perfil=bootstrap"
            + "; truncado=" + output.truncated()
            + "; stdoutLineas=" + output.stdoutLines()
            + "; stderrLineas=" + output.stderrLines()
            + "; lectura=" + (output.readerFailed() ? "interrumpida" : "completa");
    }

    public static void validate(LaunchRequest request) {
        if (request == null) {
            throw new BootstrapLaunchException(MISSING_REQUEST);
        }
        requireFile(request.javaExecutable(), MISSING_JAVA);
        requireFile(request.backendJar(), MISSING_JAR);
        requireFile(request.localConfigFile(), MISSING_CONFIG);
        if (request.workingDirectory() == null || !Files.isDirectory(request.workingDirectory())) {
            throw new BootstrapLaunchException(MISSING_WORKDIR);
        }
    }

    private static void requireFile(Path path, String message) {
        if (path == null || !Files.isRegularFile(path)) {
            throw new BootstrapLaunchException(message);
        }
    }

    private static void closeStreams(Process process) {
        if (process == null) {
            return;
        }
        closeQuietly(process.getInputStream());
        closeQuietly(process.getErrorStream());
        closeQuietly(process.getOutputStream());
    }

    private static void closeQuietly(InputStream stream) {
        if (stream == null) {
            return;
        }
        try {
            stream.close();
        } catch (IOException ex) {
            // El proceso ya terminó; no hay un mensaje útil para la interfaz.
        }
    }

    private static void closeQuietly(OutputStream stream) {
        if (stream == null) {
            return;
        }
        try {
            stream.close();
        } catch (IOException ex) {
            // El proceso ya terminó; no hay un mensaje útil para la interfaz.
        }
    }
}
