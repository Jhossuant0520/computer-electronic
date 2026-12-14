package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap.BootstrapDatasourceGuard.BootstrapDatasourceException;

/**
 * Ejecuta el alta del primer ADMIN únicamente con perfil {@code bootstrap}.
 * No se registra como endpoint HTTP.
 * <p>
 * Orden: validar DataSource → resolver credenciales → crear ADMIN.
 * Las excepciones salen del servicio {@code @Transactional} y se traducen aquí
 * a {@code FAILED} (fuera del límite transaccional → rollback ya aplicado).
 */
@Component
@Profile("bootstrap")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class BootstrapAdminRunner implements ApplicationRunner {

    private static final Logger logger = LoggerFactory.getLogger(BootstrapAdminRunner.class);

    private final BootstrapAdminService bootstrapAdminService;
    private final BootstrapAdminCredentialSource credentialSource;
    private final BootstrapDatasourceGuard datasourceGuard;
    private final ConfigurableApplicationContext applicationContext;

    @Value("${app.bootstrap.exit-process:true}")
    private boolean exitProcess;

    /** Último resultado (visible en tests con exit-process=false). */
    volatile BootstrapAdminResult lastResult;

    public BootstrapAdminRunner(
            BootstrapAdminService bootstrapAdminService,
            BootstrapAdminCredentialSource credentialSource,
            BootstrapDatasourceGuard datasourceGuard,
            ConfigurableApplicationContext applicationContext) {
        this.bootstrapAdminService = bootstrapAdminService;
        this.credentialSource = credentialSource;
        this.datasourceGuard = datasourceGuard;
        this.applicationContext = applicationContext;
    }

    @Override
    public void run(ApplicationArguments args) {
        logger.info("event=bootstrap_admin_start profile=bootstrap");
        BootstrapAdminCredentials credentials = null;
        BootstrapAdminResult result;

        try {
            datasourceGuard.assertComputerElectronicOnly();

            var resolved = credentialSource.resolve();
            if (resolved.isEmpty()) {
                result = BootstrapAdminResult.failed(
                    "Sin credenciales. Define BOOTSTRAP_ADMIN_USERNAME, "
                        + "BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD y "
                        + "BOOTSTRAP_ADMIN_EMAIL_OWNED=yes, o usa consola interactiva. "
                        + "Luego limpia las variables en un bloque finally de PowerShell.");
                logger.error("event=bootstrap_admin_failed reason=missing_credentials");
            } else {
                credentials = resolved.get();
                result = bootstrapAdminService.createFirstAdmin(credentials);
            }
        } catch (BootstrapDatasourceException ex) {
            result = BootstrapAdminResult.failed(ex.getMessage());
            logger.error("event=bootstrap_admin_failed reason=datasource_guard");
        } catch (BootstrapAdminException ex) {
            // Mensaje ya sanitizado; la TX del servicio ya hizo rollback al propagar
            result = BootstrapAdminResult.failed(ex.getMessage());
            logger.error("event=bootstrap_admin_failed reason=bootstrap_admin_exception");
        } catch (RuntimeException ex) {
            result = BootstrapAdminResult.failed(
                "Error inesperado durante el bootstrap. No se expone detalle sensible.");
            logger.error("event=bootstrap_admin_failed reason={}", ex.getClass().getSimpleName());
        } finally {
            if (credentials != null) {
                credentials.clearPassword();
            }
        }

        this.lastResult = result;

        if (result.status() == BootstrapAdminResult.Status.CREATED) {
            logger.info("event=bootstrap_admin_done status=CREATED detail={}", result.message());
        } else if (result.status() == BootstrapAdminResult.Status.SKIPPED_ALREADY_EXISTS) {
            logger.info("event=bootstrap_admin_done status=SKIPPED detail={}", result.message());
        } else {
            logger.error("event=bootstrap_admin_done status=FAILED detail={}", result.message());
        }

        int exitCode = result.exitCode();
        if (exitProcess) {
            int code = SpringApplication.exit(applicationContext, () -> exitCode);
            System.exit(code);
        }
    }
}
