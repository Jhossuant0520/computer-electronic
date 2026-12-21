package com.ce.dbmigrate;

import java.sql.SQLException;

import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.exception.FlywayValidateException;
import org.flywaydb.core.internal.exception.FlywayMigrateException;
import org.flywaydb.core.internal.exception.FlywaySqlException;

public final class ErrorClassifier {

    private ErrorClassifier() {
    }

    public static int classify(Throwable error, String command) {
        if (error instanceof RunnerFailure failure) {
            return failure.exitCode();
        }
        if (isConnectionFailure(error)) {
            return ExitCode.CONNECTION;
        }
        for (Throwable current = error; current != null; current = current.getCause()) {
            if (current instanceof FlywayValidateException) {
                return ExitCode.VALIDATION;
            }
            if (current instanceof FlywayMigrateException) {
                return ExitCode.MIGRATION;
            }
        }
        if (containsFlyway(error)) {
            return "validate".equals(command) ? ExitCode.VALIDATION : ExitCode.MIGRATION;
        }
        return ExitCode.UNEXPECTED;
    }

    public static String publicMessage(Throwable error, Redactor redactor, int code) {
        String reason = switch (code) {
            case ExitCode.CONFIG -> "configuracion_invalida";
            case ExitCode.CONNECTION -> "conexion_fallida";
            case ExitCode.VALIDATION -> "validacion_fallida";
            case ExitCode.MIGRATION -> "migracion_fallida";
            default -> "error_inesperado";
        };
        return "event=db_migrate_failed reason=" + reason + " exit=" + code + " detalle=" + brief(error, redactor);
    }

    public static String brief(Throwable error, Redactor redactor) {
        StringBuilder text = new StringBuilder();
        int depth = 0;
        for (Throwable current = error; current != null && depth < 4; current = current.getCause(), depth++) {
            if (depth > 0) {
                text.append(" | ");
            }
            text.append(current.getClass().getSimpleName());
            String message = publishable(current.getMessage());
            if (!message.isEmpty()) {
                text.append(": ").append(message);
            }
        }
        String safe = redactor.apply(text.toString());
        if (safe.length() > 500) {
            return safe.substring(0, 500) + "...";
        }
        return safe;
    }

    /** Una sola línea, sin marcos de pila ni causas anidadas en formato de traza. */
    public static String publishable(String message) {
        if (message == null || message.isBlank()) {
            return "";
        }
        StringBuilder kept = new StringBuilder();
        for (String line : message.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()
                || trimmed.startsWith("at ")
                || trimmed.startsWith("Caused by:")
                || trimmed.startsWith("... ")
                || trimmed.startsWith("Suppressed:")) {
                continue;
            }
            if (!kept.isEmpty()) {
                kept.append(' ');
            }
            kept.append(trimmed);
        }
        return kept.toString();
    }

    private static boolean containsFlyway(Throwable error) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            if (current instanceof FlywayException) {
                return true;
            }
        }
        return false;
    }

    private static boolean isConnectionFailure(Throwable error) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            if (current instanceof FlywaySqlException flywaySql
                && isConnection(flywaySql.getSqlState(), flywaySql.getSqlErrorCode())) {
                return true;
            }
            if (current instanceof SQLException sql && isConnection(sql.getSQLState(), sql.getErrorCode())) {
                return true;
            }
        }
        return false;
    }

    static boolean isConnection(String sqlState, int vendorCode) {
        if (sqlState != null) {
            if (sqlState.startsWith("08") || "28000".equals(sqlState)) {
                return true;
            }
        }
        return switch (vendorCode) {
            case 1044, 1045, 1049, 1698, 2002, 2003, 2006, 2013 -> true;
            default -> false;
        };
    }
}
