package com.ce.bootstrap.desktop.process;

/**
 * Proceso de prueba. Informa presencia o ausencia de variables y no imprime sus valores.
 */
public final class ProbeProcess {

    private ProbeProcess() {
    }

    public static void main(String[] args) throws Exception {
        String mode = args.length == 0 ? "0" : args[0];
        if ("sleep".equals(mode)) {
            Thread.sleep(Long.parseLong(args[1]));
            System.exit(0);
        }
        if ("env".equals(mode)) {
            System.out.println("CANARY-STDOUT");
            System.err.println("CANARY-STDERR");
            System.exit(environmentStatus());
        }
        if ("streams".equals(mode)) {
            System.out.println("CANARY-STDOUT");
            System.err.println("CANARY-STDERR");
            System.exit(0);
        }
        if ("flood".equals(mode)) {
            for (int i = 0; i < 250; i++) {
                System.out.println("linea " + i);
            }
            System.err.println("CANARY-STDERR");
            System.exit(0);
        }
        System.out.println("event=probe");
        System.err.println("stderr-ok");
        System.exit(Integer.parseInt(mode));
    }

    private static int environmentStatus() {
        String root = System.getenv("SystemRoot");
        String path = System.getenv("PATH");
        if (!present("BOOTSTRAP_ADMIN_PASSWORD")) {
            return 11;
        }
        if (!"bootstrap".equals(System.getenv("SPRING_PROFILES_ACTIVE"))) {
            return 12;
        }
        if (!present("CE_CONFIG_FILE")) {
            return 13;
        }
        if (root == null || root.isBlank()) {
            return 14;
        }
        if (path == null || !path.equalsIgnoreCase(root + "\\System32")) {
            return 15;
        }
        if (!absent("DB_PASSWORD")) {
            return 16;
        }
        if (!absent("DB_URL")) {
            return 17;
        }
        if (!absent("DB_USERNAME")) {
            return 18;
        }
        if (!absent("JWT_SECRET")) {
            return 19;
        }
        if (!absent("MAIL_PASSWORD")) {
            return 20;
        }
        if (!absent("MAIL_USERNAME")) {
            return 21;
        }
        if (!absent("TOKEN_ACCESO")) {
            return 22;
        }
        return 0;
    }

    private static boolean present(String key) {
        String value = System.getenv(key);
        return value != null && !value.isEmpty();
    }

    private static boolean absent(String key) {
        String value = System.getenv(key);
        return value == null || value.isEmpty();
    }
}
