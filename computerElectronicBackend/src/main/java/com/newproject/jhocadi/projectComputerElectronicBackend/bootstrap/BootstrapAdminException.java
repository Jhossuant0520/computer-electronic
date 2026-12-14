package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

/**
 * Error de bootstrap que debe salir del límite {@code @Transactional}
 * para forzar rollback. El mensaje es seguro para logs/UI (sin secretos).
 */
public class BootstrapAdminException extends RuntimeException {

    public BootstrapAdminException(String safeMessage) {
        super(safeMessage);
    }

    public BootstrapAdminException(String safeMessage, Throwable cause) {
        super(safeMessage, cause);
    }
}
