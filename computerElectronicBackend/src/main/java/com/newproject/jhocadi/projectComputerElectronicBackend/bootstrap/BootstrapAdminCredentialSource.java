package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

import java.io.Console;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Origen de credenciales para Windows/PC1.
 * Preferencia: variables de entorno temporales (fiables en IDE/PowerShell).
 * Fallback: consola interactiva si {@link System#console()} está disponible.
 */
@Component
@org.springframework.context.annotation.Profile("bootstrap")
public class BootstrapAdminCredentialSource {

    public static final String ENV_USERNAME = "BOOTSTRAP_ADMIN_USERNAME";
    public static final String ENV_EMAIL = "BOOTSTRAP_ADMIN_EMAIL";
    public static final String ENV_PASSWORD = "BOOTSTRAP_ADMIN_PASSWORD";
    public static final String ENV_EMAIL_OWNED = "BOOTSTRAP_ADMIN_EMAIL_OWNED";

    public Optional<BootstrapAdminCredentials> resolve() {
        Optional<BootstrapAdminCredentials> fromEnv = fromEnvironment();
        if (fromEnv.isPresent()) {
            return fromEnv;
        }
        return fromConsole();
    }

    Optional<BootstrapAdminCredentials> fromEnvironment() {
        String username = trimToNull(System.getenv(ENV_USERNAME));
        String email = trimToNull(System.getenv(ENV_EMAIL));
        String password = System.getenv(ENV_PASSWORD);
        String owned = System.getenv(ENV_EMAIL_OWNED);

        if (username == null && email == null && !StringUtils.hasText(password)) {
            return Optional.empty();
        }

        if (username == null || email == null || !StringUtils.hasText(password)) {
            return Optional.of(new BootstrapAdminCredentials(
                username,
                email,
                password != null ? password.toCharArray() : null,
                isOwnedConfirmed(owned)));
        }

        return Optional.of(new BootstrapAdminCredentials(
            username,
            email,
            password.toCharArray(),
            isOwnedConfirmed(owned)));
    }

    Optional<BootstrapAdminCredentials> fromConsole() {
        Console console = System.console();
        if (console == null) {
            return Optional.empty();
        }

        String username = trimToNull(console.readLine("Bootstrap ADMIN username: "));
        String email = trimToNull(console.readLine("Bootstrap ADMIN email: "));
        char[] password = console.readPassword("Bootstrap ADMIN password: ");
        char[] confirm = console.readPassword("Confirm password: ");
        String ownedLine = console.readLine(
            "Confirmas que controlas este correo y autorizas marcarlo como verificado? (yes/no): ");

        if (password == null || confirm == null || !java.util.Arrays.equals(password, confirm)) {
            if (password != null) {
                java.util.Arrays.fill(password, '\0');
            }
            if (confirm != null) {
                java.util.Arrays.fill(confirm, '\0');
            }
            return Optional.of(new BootstrapAdminCredentials(username, email, null, false));
        }
        java.util.Arrays.fill(confirm, '\0');

        return Optional.of(new BootstrapAdminCredentials(
            username,
            email,
            password,
            isOwnedConfirmed(ownedLine)));
    }

    /**
     * Confirmación explícita local: únicamente {@code yes} (sin distinguir mayúsculas).
     * Proceso exclusivo de PC1; no sustituye autenticación adicional.
     */
    static boolean isOwnedConfirmed(String raw) {
        if (!StringUtils.hasText(raw)) {
            return false;
        }
        return "yes".equalsIgnoreCase(raw.trim());
    }

    private static String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }
}
