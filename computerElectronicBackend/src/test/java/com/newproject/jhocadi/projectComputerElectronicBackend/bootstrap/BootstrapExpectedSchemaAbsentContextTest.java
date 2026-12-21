package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap.BootstrapDatasourceGuard.BootstrapDatasourceException;

/**
 * Sin {@code app.bootstrap.expected-schema} el contexto arranca (la validación no corre al
 * construir el bean) y el guard solo admite {@code computer_electronic}. El H2 del perfil
 * de test se llama {@code ce_test}, por lo que se bloquea.
 */
class BootstrapExpectedSchemaAbsentContextTest extends AbstractBootstrapSchemaContextTest {

    @Test
    @DisplayName("Propiedad ausente: el contexto arranca y el guard bloquea otro schema")
    void guardBloqueaOtroSchema() {
        assertThat(environment.containsProperty(BootstrapDatasourceGuard.EXPECTED_SCHEMA_PROPERTY)).isFalse();
        assertThatThrownBy(guard::assertExpectedSchema)
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("ce_test")
            .hasMessageContaining(BootstrapDatasourceGuard.EXPECTED_SCHEMA_PROPERTY);
    }

    @Test
    @DisplayName("Runner: FAILED (código 1) sin resolver credenciales ni llamar al servicio")
    void runnerFailed() {
        assertThat(runner.lastResult.status()).isEqualTo(BootstrapAdminResult.Status.FAILED);
        assertThat(runner.lastResult.exitCode()).isEqualTo(1);
        verifyNoInteractions(credentialSource);
        verifyNoInteractions(bootstrapAdminService);
    }
}
