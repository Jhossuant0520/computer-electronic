package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap.BootstrapDatasourceGuard.BootstrapDatasourceException;

/**
 * El Runner captura excepciones fuera del {@code @Transactional} del servicio
 * y las traduce a {@code FAILED} sin absorber el rollback.
 */
@ExtendWith(MockitoExtension.class)
class BootstrapAdminRunnerExceptionMappingTest {

    @Mock
    private BootstrapAdminService bootstrapAdminService;
    @Mock
    private BootstrapAdminCredentialSource credentialSource;
    @Mock
    private BootstrapDatasourceGuard datasourceGuard;
    @Mock
    private ConfigurableApplicationContext applicationContext;

    private BootstrapAdminRunner runner;

    @BeforeEach
    void setUp() {
        runner = new BootstrapAdminRunner(
            bootstrapAdminService, credentialSource, datasourceGuard, applicationContext);
        ReflectionTestUtils.setField(runner, "exitProcess", false);
        org.mockito.Mockito.lenient().doNothing().when(datasourceGuard).assertExpectedSchema();
    }

    @Test
    @DisplayName("Excepción del servicio → Runner FAILED (mensaje seguro)")
    void excepcionServicioAFailed() {
        when(credentialSource.resolve()).thenReturn(Optional.of(
            new BootstrapAdminCredentials("ceo", "ceo@ce.local", "SecretPass1!".toCharArray(), true)));
        when(bootstrapAdminService.createFirstAdmin(any()))
            .thenThrow(new BootstrapAdminException(
                "Conflicto de integridad al persistir. No se creó el administrador."));

        runner.run(new DefaultApplicationArguments(new String[] {}));

        assertThat(runner.lastResult.status()).isEqualTo(BootstrapAdminResult.Status.FAILED);
        assertThat(runner.lastResult.exitCode()).isEqualTo(1);
        assertThat(runner.lastResult.message()).doesNotContain("SecretPass");
        assertThat(runner.lastResult.message()).doesNotContain("$2a$");
        verify(bootstrapAdminService).createFirstAdmin(any());
    }

    @Test
    @DisplayName("RuntimeException genérica → FAILED sin filtrar secretos")
    void runtimeGenericaAFailed() {
        when(credentialSource.resolve()).thenReturn(Optional.of(
            new BootstrapAdminCredentials("ceo", "ceo@ce.local", "SecretPass1!".toCharArray(), true)));
        when(bootstrapAdminService.createFirstAdmin(any()))
            .thenThrow(new IllegalStateException("password=SecretPass1! hash=$2a$10$abc"));

        runner.run(new DefaultApplicationArguments(new String[] {}));

        assertThat(runner.lastResult.status()).isEqualTo(BootstrapAdminResult.Status.FAILED);
        assertThat(runner.lastResult.message()).doesNotContain("SecretPass");
        assertThat(runner.lastResult.message()).doesNotContain("$2a$");
    }

    @Test
    @DisplayName("DataSourceGuard en Runner → FAILED sin invocar servicio")
    void guardEnRunnerSinServicio() {
        doThrow(new BootstrapDatasourceException("Bootstrap bloqueado: solarfishdb"))
            .when(datasourceGuard).assertExpectedSchema();

        runner.run(new DefaultApplicationArguments(new String[] {}));

        assertThat(runner.lastResult.status()).isEqualTo(BootstrapAdminResult.Status.FAILED);
        assertThat(runner.lastResult.exitCode()).isEqualTo(1);
        assertThat(runner.lastResult.message()).contains("solarfishdb");
        verifyNoInteractions(bootstrapAdminService);
        verifyNoInteractions(credentialSource);
    }

    @Test
    @DisplayName("CREATED / SKIPPED desde servicio se preservan")
    void createdYSkippedPreservados() {
        when(credentialSource.resolve()).thenReturn(Optional.of(
            new BootstrapAdminCredentials("ceo", "ceo@ce.local", "SecretPass1!".toCharArray(), true)));
        when(bootstrapAdminService.createFirstAdmin(any()))
            .thenReturn(BootstrapAdminResult.created("ceo"));

        runner.run(new DefaultApplicationArguments(new String[] {}));
        assertThat(runner.lastResult.status()).isEqualTo(BootstrapAdminResult.Status.CREATED);
        assertThat(runner.lastResult.exitCode()).isZero();

        when(bootstrapAdminService.createFirstAdmin(any()))
            .thenReturn(BootstrapAdminResult.skipped());
        runner.run(new DefaultApplicationArguments(new String[] {}));
        assertThat(runner.lastResult.status()).isEqualTo(BootstrapAdminResult.Status.SKIPPED_ALREADY_EXISTS);
        assertThat(runner.lastResult.exitCode()).isEqualTo(2);
    }
}
