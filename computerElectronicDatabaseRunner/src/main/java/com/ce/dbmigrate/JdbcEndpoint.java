package com.ce.dbmigrate;

import java.util.Locale;

/** Host, puerto y schema de una URL JDBC simple. No conserva usuario ni contraseña. */
public record JdbcEndpoint(String scheme, String host, int port, String schema) {

    public enum Role {
        FLYWAY,
        APPLICATION
    }

    public String canonicalHost() {
        String normalized = host.toLowerCase(Locale.ROOT);
        if ("localhost".equals(normalized)
            || "127.0.0.1".equals(normalized)
            || "::1".equals(normalized)
            || "0:0:0:0:0:0:0:1".equals(normalized)) {
            return "loopback";
        }
        return normalized;
    }

    public boolean sameTarget(JdbcEndpoint other) {
        return canonicalHost().equals(other.canonicalHost())
            && port == other.port
            && schema.equals(other.schema);
    }

    public static JdbcEndpoint parse(String raw, Role role) {
        if (raw == null || raw.isBlank()) {
            throw invalid(role);
        }
        String url = raw.trim();
        if (containsCredentials(url)) {
            throw new RunnerFailure(
                ExitCode.CONFIG,
                "Una URL JDBC incluye usuario o contraseña. "
                    + "Use solo CE_FLYWAY_USER y CE_FLYWAY_PASSWORD.");
        }
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.contains("replication:")
            || lower.contains("failover:")
            || lower.contains("loadbalance:")
            || lower.contains("sequential:")
            || lower.contains("aurora:")) {
            throw new RunnerFailure(
                ExitCode.CONFIG,
                "No se admiten URL JDBC de replicación, failover o balanceo.");
        }

        String prefix;
        String scheme;
        if (lower.startsWith("jdbc:mariadb://")) {
            prefix = "jdbc:mariadb://";
            scheme = "mariadb";
        } else if (lower.startsWith("jdbc:mysql://")) {
            if (role == Role.FLYWAY) {
                throw new RunnerFailure(
                    ExitCode.CONFIG,
                    "CE_FLYWAY_URL debe comenzar por jdbc:mariadb://.");
            }
            prefix = "jdbc:mysql://";
            scheme = "mysql";
        } else if (role == Role.FLYWAY) {
            throw new RunnerFailure(ExitCode.CONFIG, "CE_FLYWAY_URL debe comenzar por jdbc:mariadb://.");
        } else {
            throw new RunnerFailure(
                ExitCode.CONFIG,
                "La URL de la aplicación debe comenzar por jdbc:mariadb:// o jdbc:mysql://.");
        }

        String remainder = url.substring(prefix.length());
        int query = remainder.indexOf('?');
        if (query >= 0) {
            remainder = remainder.substring(0, query);
        }
        if (remainder.indexOf('@') >= 0
            || remainder.indexOf(',') >= 0
            || remainder.indexOf('(') >= 0
            || remainder.toLowerCase(Locale.ROOT).contains("address=")) {
            throw invalid(role);
        }

        String host;
        Integer explicitPort = null;
        String path;
        if (remainder.startsWith("[")) {
            int close = remainder.indexOf(']');
            if (close <= 1) {
                throw invalid(role);
            }
            host = remainder.substring(1, close);
            String after = remainder.substring(close + 1);
            if (after.startsWith(":")) {
                int slash = after.indexOf('/');
                if (slash < 2) {
                    throw invalid(role);
                }
                explicitPort = parsePort(after.substring(1, slash));
                path = after.substring(slash + 1);
            } else if (after.startsWith("/")) {
                path = after.substring(1);
            } else {
                throw invalid(role);
            }
        } else {
            int slash = remainder.indexOf('/');
            if (slash <= 0) {
                throw invalid(role);
            }
            String hostPort = remainder.substring(0, slash);
            path = remainder.substring(slash + 1);
            int colon = hostPort.lastIndexOf(':');
            if (colon >= 0) {
                host = hostPort.substring(0, colon);
                explicitPort = parsePort(hostPort.substring(colon + 1));
            } else {
                host = hostPort;
            }
        }

        int semi = path.indexOf(';');
        if (semi >= 0) {
            path = path.substring(0, semi);
        }
        while (path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        if (host.isBlank() || path.isBlank() || path.indexOf('/') >= 0) {
            throw invalid(role);
        }
        return new JdbcEndpoint(scheme, host, explicitPort == null ? 3306 : explicitPort, path);
    }

    private static boolean containsCredentials(String url) {
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.contains("password=") || lower.contains("user=") || lower.contains("pwd=")) {
            return true;
        }
        int scheme = lower.indexOf("://");
        if (scheme < 0) {
            return false;
        }
        String after = url.substring(scheme + 3);
        int at = after.indexOf('@');
        int slash = after.indexOf('/');
        return at >= 0 && (slash < 0 || at < slash);
    }

    private static int parsePort(String token) {
        if (token == null || token.isBlank() || !token.chars().allMatch(Character::isDigit)) {
            throw new RunnerFailure(
                ExitCode.CONFIG,
                "No se pudo leer el host, el puerto o el nombre de base de una URL JDBC.");
        }
        int port;
        try {
            port = Integer.parseInt(token);
        } catch (NumberFormatException ex) {
            throw new RunnerFailure(
                ExitCode.CONFIG,
                "No se pudo leer el host, el puerto o el nombre de base de una URL JDBC.");
        }
        if (port < 1 || port > 65535) {
            throw new RunnerFailure(
                ExitCode.CONFIG,
                "No se pudo leer el host, el puerto o el nombre de base de una URL JDBC.");
        }
        return port;
    }

    private static RunnerFailure invalid(Role role) {
        if (role == Role.FLYWAY) {
            return new RunnerFailure(
                ExitCode.CONFIG,
                "No se pudo leer el host, el puerto o el nombre de base de CE_FLYWAY_URL.");
        }
        return new RunnerFailure(
            ExitCode.CONFIG,
            "No se pudo leer el host, el puerto o el nombre de base de la URL de la aplicación.");
    }
}
