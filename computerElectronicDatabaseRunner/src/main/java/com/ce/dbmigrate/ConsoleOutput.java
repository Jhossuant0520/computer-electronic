package com.ce.dbmigrate;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Salida estándar, salida de error y archivo de registro. Todo pasa por el redactor. */
public final class ConsoleOutput implements AutoCloseable {

    private final PrintStream out;
    private final PrintStream err;
    private final BufferedWriter log;
    private final Redactor redactor;

    private ConsoleOutput(PrintStream out, PrintStream err, BufferedWriter log, Redactor redactor) {
        this.out = out;
        this.err = err;
        this.log = log;
        this.redactor = redactor;
    }

    public static ConsoleOutput open(
        EnvironmentVariables env,
        PrintStream out,
        PrintStream err,
        Redactor redactor
    ) {
        String configured = env.get("CE_DB_MIGRATE_LOG");
        if (configured == null || configured.isBlank()) {
            return new ConsoleOutput(out, err, null, redactor);
        }
        Path path = Path.of(configured.trim());
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            BufferedWriter writer = Files.newBufferedWriter(
                path,
                StandardCharsets.UTF_8,
                java.nio.file.StandardOpenOption.CREATE,
                java.nio.file.StandardOpenOption.APPEND);
            return new ConsoleOutput(out, err, writer, redactor);
        } catch (IOException ex) {
            throw new RunnerFailure(
                ExitCode.CONFIG,
                "No se pudo abrir el archivo de registro.",
                ex);
        }
    }

    public void info(String line) {
        write(out, line);
    }

    public void error(String line) {
        write(err, line);
    }

    private void write(PrintStream stream, String line) {
        String safe = redactor.apply(line);
        stream.println(safe);
        if (log == null) {
            return;
        }
        try {
            log.write(safe);
            log.newLine();
            log.flush();
        } catch (IOException ex) {
            stream.println("event=db_migrate_failed reason=registro_no_escribible exit=10");
        }
    }

    @Override
    public void close() {
        if (log == null) {
            return;
        }
        try {
            log.close();
        } catch (IOException ignored) {
            err.println("event=db_migrate_failed reason=registro_no_cerrado exit=70");
        }
    }
}
