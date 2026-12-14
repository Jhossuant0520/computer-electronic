package com.ce.bootstrap.desktop.process;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Vacía stdout y stderr mientras el proceso vive. No conserva el texto: la
 * interfaz solo recibe conteos y un indicador de corte. Así un secreto impreso
 * por el hijo no depende de una expresión regular para quedar fuera de la pantalla.
 */
public final class ProcessOutputReader {

    public static final int MAX_LINES = 200;
    public static final int MAX_LINE_CHARS = 512;

    private ProcessOutputReader() {
    }

    public record SafeOutput(int stdoutLines, int stderrLines, boolean truncated, boolean readerFailed) {
    }

    public static Reading start(Process process) {
        ExecutorService readers = Executors.newFixedThreadPool(2, runnable -> {
            Thread thread = new Thread(runnable, "bootstrap-output");
            thread.setDaemon(true);
            return thread;
        });
        Future<Capture> stdout = readers.submit(() -> drain(process.getInputStream()));
        Future<Capture> stderr = readers.submit(() -> drain(process.getErrorStream()));
        return new Reading(readers, stdout, stderr);
    }

    public static final class Reading implements AutoCloseable {
        private final ExecutorService readers;
        private final Future<Capture> stdout;
        private final Future<Capture> stderr;
        private final AtomicBoolean closed = new AtomicBoolean(false);

        private Reading(ExecutorService readers, Future<Capture> stdout, Future<Capture> stderr) {
            this.readers = readers;
            this.stdout = stdout;
            this.stderr = stderr;
        }

        public SafeOutput await(Duration budget) {
            Duration wait = budget == null || budget.isNegative() || budget.isZero()
                ? Duration.ofSeconds(2)
                : budget;
            try {
                Capture out = stdout.get(wait.toMillis(), TimeUnit.MILLISECONDS);
                Capture err = stderr.get(wait.toMillis(), TimeUnit.MILLISECONDS);
                return new SafeOutput(
                    out.lines(),
                    err.lines(),
                    out.truncated() || err.truncated(),
                    out.failed() || err.failed());
            } catch (Exception ex) {
                stdout.cancel(true);
                stderr.cancel(true);
                return new SafeOutput(0, 0, false, true);
            } finally {
                close();
            }
        }

        @Override
        public void close() {
            if (!closed.compareAndSet(false, true)) {
                return;
            }
            readers.shutdownNow();
            try {
                if (!readers.awaitTermination(1, TimeUnit.SECONDS)) {
                    readers.shutdownNow();
                }
            } catch (InterruptedException ex) {
                readers.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }

    private static Capture drain(InputStream stream) {
        int lines = 0;
        boolean truncated = false;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            while (true) {
                int kind = skipLine(reader);
                if (kind == 0) {
                    break;
                }
                if (lines < Integer.MAX_VALUE) {
                    lines++;
                }
                if (lines > MAX_LINES || kind == 2) {
                    truncated = true;
                }
            }
        } catch (Exception ex) {
            return new Capture(lines, truncated, true);
        }
        return new Capture(lines, truncated, false);
    }

    /**
     * @return 0 al terminar el stream, 1 si consumió una línea, 2 si la línea superó el tope
     */
    private static int skipLine(BufferedReader reader) throws IOException {
        boolean any = false;
        boolean longLine = false;
        int count = 0;
        while (true) {
            int ch = reader.read();
            if (ch < 0) {
                if (!any) {
                    return 0;
                }
                return longLine ? 2 : 1;
            }
            any = true;
            if (ch == '\n') {
                return longLine ? 2 : 1;
            }
            if (ch == '\r') {
                continue;
            }
            count++;
            if (count > MAX_LINE_CHARS) {
                longLine = true;
            }
        }
    }

    private record Capture(int lines, boolean truncated, boolean failed) {
    }
}
