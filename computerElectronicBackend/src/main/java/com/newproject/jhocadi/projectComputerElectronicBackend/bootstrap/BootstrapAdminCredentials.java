package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

/**
 * Credenciales en memoria para el bootstrap. No persistir ni registrar el password.
 */
public record BootstrapAdminCredentials(
        String username,
        String email,
        char[] password,
        boolean emailOwnedConfirmed
) {
    public void clearPassword() {
        if (password != null) {
            java.util.Arrays.fill(password, '\0');
        }
    }
}
