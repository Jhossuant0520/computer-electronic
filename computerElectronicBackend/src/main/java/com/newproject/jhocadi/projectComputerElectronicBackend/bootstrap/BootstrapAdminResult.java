package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

public record BootstrapAdminResult(Status status, String message) {

    public enum Status {
        CREATED,
        SKIPPED_ALREADY_EXISTS,
        FAILED
    }

    /** Solo CREATED cuenta como éxito pleno de creación. */
    public boolean isCreated() {
        return status == Status.CREATED;
    }

    /**
     * Códigos de proceso:
     * <ul>
     *   <li>0 — CREATED</li>
     *   <li>2 — SKIPPED_ALREADY_EXISTS</li>
     *   <li>1 — FAILED</li>
     * </ul>
     */
    public int exitCode() {
        return switch (status) {
            case CREATED -> 0;
            case SKIPPED_ALREADY_EXISTS -> 2;
            case FAILED -> 1;
        };
    }

    public static BootstrapAdminResult created(String username) {
        return new BootstrapAdminResult(
            Status.CREATED,
            "Administrador creado: " + username);
    }

    public static BootstrapAdminResult skipped() {
        return new BootstrapAdminResult(
            Status.SKIPPED_ALREADY_EXISTS,
            "Ya existe al menos un usuario ADMIN. Bootstrap omitido.");
    }

    public static BootstrapAdminResult failed(String message) {
        return new BootstrapAdminResult(Status.FAILED, message);
    }
}
