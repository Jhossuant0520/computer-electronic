package com.ce.dbmigrate;

import java.util.Locale;
import java.util.Set;

/** Acepta solo info, validate y migrate. No repite el argumento recibido: podría ser un secreto. */
public final class Commands {

    private static final Set<String> ENABLED = Set.of("info", "validate", "migrate");
    private static final Set<String> DISABLED = Set.of("clean", "repair", "baseline", "undo");

    private Commands() {
    }

    public static String parse(String[] args) {
        if (args == null || args.length == 0) {
            throw new RunnerFailure(ExitCode.CONFIG, usage());
        }
        if (args.length == 1 && ("--help".equals(args[0]) || "-h".equals(args[0]))) {
            throw new RunnerFailure(ExitCode.OK, usage());
        }
        if (args.length != 1) {
            throw new RunnerFailure(
                ExitCode.CONFIG,
                "Indique un solo comando: info, validate o migrate. "
                    + "Las credenciales no se aceptan como argumentos.");
        }
        String command = args[0] == null ? "" : args[0].trim().toLowerCase(Locale.ROOT);
        if (DISABLED.contains(command)) {
            throw new RunnerFailure(
                ExitCode.CONFIG,
                "Comando deshabilitado. Solo se permiten info, validate y migrate.");
        }
        if (!ENABLED.contains(command)) {
            throw new RunnerFailure(
                ExitCode.CONFIG,
                "Comando no reconocido. Solo se permiten info, validate y migrate.");
        }
        return command;
    }

    public static String usage() {
        return """
            Uso: java -jar ce-db-migrate.jar <comando>
            Comandos: info | validate | migrate
            Variables: CE_FLYWAY_URL, CE_FLYWAY_USER, CE_FLYWAY_PASSWORD
            Archivo de instalacion: CE_CONFIG_FILE, o backend/application-local.properties
            Registro opcional: CE_DB_MIGRATE_LOG
            Codigos: 0 exito, 10 configuracion, 11 conexion, 20 validacion, 30 migracion, 70 inesperado
            info no abre una conexion JDBC.
            """;
    }
}
