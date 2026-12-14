package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.newproject.jhocadi.projectComputerElectronicBackend.model.AccesModel.modelRolUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.model.AccesModel.modelUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.repository.AccesRepo.repositoryRolUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.repository.AccesRepo.repositoryUsuario;

@Service
@Profile("bootstrap")
public class BootstrapAdminService {

    private static final Logger logger = LoggerFactory.getLogger(BootstrapAdminService.class);

    public static final String ROL_ADMIN = "ADMIN";
    private static final int USERNAME_MIN = 3;
    private static final int USERNAME_MAX = 50;
    private static final int PASSWORD_MIN = 8;
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
        "^[A-Za-z0-9_!#$%&'*+/=?`{|}~^.-]+@[A-Za-z0-9.-]+$");
    private static final Pattern PASSWORD_UPPER = Pattern.compile("[A-Z]");
    private static final Pattern PASSWORD_LOWER = Pattern.compile("[a-z]");
    private static final Pattern PASSWORD_DIGIT = Pattern.compile("[0-9]");
    private static final Pattern PASSWORD_SPECIAL = Pattern.compile("[^A-Za-z0-9]");

    private final repositoryUsuario usuarioRepo;
    private final repositoryRolUsuario rolRepo;
    private final BCryptPasswordEncoder passwordEncoder;
    private final BootstrapDatasourceGuard datasourceGuard;
    private final Object lock = new Object();

    public BootstrapAdminService(
            repositoryUsuario usuarioRepo,
            repositoryRolUsuario rolRepo,
            BCryptPasswordEncoder passwordEncoder,
            BootstrapDatasourceGuard datasourceGuard) {
        this.usuarioRepo = usuarioRepo;
        this.rolRepo = rolRepo;
        this.passwordEncoder = passwordEncoder;
        this.datasourceGuard = datasourceGuard;
    }

    /**
     * Crea el primer ADMIN de forma idempotente.
     * <p>
     * Transacción: este método es el límite {@code @Transactional}. Los resultados
     * esperados ({@code CREATED}/{@code SKIPPED}/validación {@code FAILED} sin escritura)
     * se retornan normalmente. Los errores de persistencia/bloqueo se propagan como
     * {@link BootstrapAdminException} (u otras runtime) para forzar rollback; el Runner
     * los traduce a {@code FAILED} fuera de la transacción.
     */
    @Transactional
    public BootstrapAdminResult createFirstAdmin(BootstrapAdminCredentials credentials) {
        // Propaga BootstrapDatasourceException → rollback (sin escrituras) + Runner
        datasourceGuard.assertComputerElectronicOnly();

        synchronized (lock) {
            return doCreateFirstAdmin(credentials);
        }
    }

    private BootstrapAdminResult doCreateFirstAdmin(BootstrapAdminCredentials credentials) {
        try {
            if (credentials == null) {
                return BootstrapAdminResult.failed("Faltan credenciales de bootstrap.");
            }

            String validationError = validate(credentials);
            if (validationError != null) {
                return BootstrapAdminResult.failed(validationError);
            }

            modelRolUsuario adminRol;
            try {
                adminRol = rolRepo.findByNombreRolForUpdate(ROL_ADMIN).orElse(null);
            } catch (PessimisticLockingFailureException ex) {
                logger.error("event=bootstrap_admin_failed reason=lock_not_acquired");
                throw new BootstrapAdminException(
                    "No se pudo obtener el bloqueo del rol ADMIN. "
                        + "Otra ejecución puede estar en curso. Reintente más tarde.",
                    ex);
            }

            if (adminRol == null) {
                logger.error("event=bootstrap_admin_failed reason=admin_role_missing");
                return BootstrapAdminResult.failed(
                    "No existe el rol ADMIN. Abortando bootstrap sin crear usuarios.");
            }

            long admins = usuarioRepo.countByRol_NombreRol(ROL_ADMIN);
            if (admins > 0) {
                logger.info("event=bootstrap_admin_skipped reason=admin_already_exists count={}", admins);
                return BootstrapAdminResult.skipped();
            }

            String username = credentials.username().trim();
            String email = credentials.email().trim();

            if (usuarioRepo.findByNombreUsuario(username).isPresent()) {
                logger.warn("event=bootstrap_admin_failed reason=username_conflict");
                return BootstrapAdminResult.failed(
                    "El nombre de usuario ya existe. No se modificó ningún registro.");
            }
            if (usuarioRepo.findByEmail(email).isPresent()) {
                logger.warn("event=bootstrap_admin_failed reason=email_conflict");
                return BootstrapAdminResult.failed(
                    "El correo ya existe. No se modificó ningún registro.");
            }

            String passwordPlain = new String(credentials.password());
            String hash;
            try {
                hash = passwordEncoder.encode(passwordPlain);
            } finally {
                passwordPlain = null;
            }

            modelUsuario admin = modelUsuario.builder()
                .nombreUsuario(username)
                .email(email)
                .passwordUsuario(hash)
                .activo(true)
                .emailVerificado(true)
                .tokenVerificacion(null)
                .tokenVerificacionExpiracion(null)
                .rol(adminRol)
                .build();

            if (usuarioRepo.countByRol_NombreRol(ROL_ADMIN) > 0) {
                logger.info("event=bootstrap_admin_skipped reason=admin_created_concurrently");
                return BootstrapAdminResult.skipped();
            }

            try {
                modelUsuario saved = usuarioRepo.save(admin);
                logger.info(
                    "event=bootstrap_admin_created userId={} username={} role={}",
                    saved.getIdUsuario(),
                    saved.getNombreUsuario(),
                    ROL_ADMIN);
                return BootstrapAdminResult.created(saved.getNombreUsuario());
            } catch (DataIntegrityViolationException ex) {
                logger.error("event=bootstrap_admin_failed reason=data_integrity");
                // Propagar fuera de @Transactional → rollback garantizado
                throw new BootstrapAdminException(
                    "Conflicto de integridad al persistir. No se creó el administrador.",
                    ex);
            }
        } finally {
            if (credentials != null) {
                credentials.clearPassword();
            }
        }
    }

    String validate(BootstrapAdminCredentials credentials) {
        if (credentials == null) {
            return "Faltan credenciales de bootstrap.";
        }
        if (!StringUtils.hasText(credentials.username())) {
            return "Username obligatorio (3-50 caracteres).";
        }
        String username = credentials.username().trim();
        if (username.length() < USERNAME_MIN || username.length() > USERNAME_MAX) {
            return "Username debe tener entre 3 y 50 caracteres.";
        }
        if (!StringUtils.hasText(credentials.email())) {
            return "Correo obligatorio.";
        }
        String email = credentials.email().trim();
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            return "Formato de correo inválido.";
        }
        String passwordError = validateBootstrapPassword(credentials.password());
        if (passwordError != null) {
            return passwordError;
        }
        if (!credentials.emailOwnedConfirmed()) {
            return "Debes confirmar que controlas el correo "
                + "(BOOTSTRAP_ADMIN_EMAIL_OWNED=yes).";
        }
        return null;
    }

    /**
     * Política específica del bootstrap (no aplica al registro público):
     * mínimo 8 caracteres, mayúscula, minúscula, dígito y carácter especial.
     */
    static String validateBootstrapPassword(char[] password) {
        if (password == null || password.length < PASSWORD_MIN) {
            return "La contraseña debe tener mínimo 8 caracteres.";
        }
        String value = new String(password);
        if (!PASSWORD_UPPER.matcher(value).find()) {
            return "La contraseña debe incluir al menos una letra mayúscula.";
        }
        if (!PASSWORD_LOWER.matcher(value).find()) {
            return "La contraseña debe incluir al menos una letra minúscula.";
        }
        if (!PASSWORD_DIGIT.matcher(value).find()) {
            return "La contraseña debe incluir al menos un número.";
        }
        if (!PASSWORD_SPECIAL.matcher(value).find()) {
            return "La contraseña debe incluir al menos un carácter especial.";
        }
        return null;
    }
}
