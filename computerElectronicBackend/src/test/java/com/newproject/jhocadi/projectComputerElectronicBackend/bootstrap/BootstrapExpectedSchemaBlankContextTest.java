package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap.BootstrapDatasourceGuard.BootstrapDatasourceException;

/** {@code app.bootstrap.expected-schema=} (clave presente y vacía) es inválida. */
@TestPropertySource(properties = "app.bootstrap.expected-schema=")
class BootstrapExpectedSchemaBlankContextTest extends AbstractBootstrapSchemaContextTest {

    @Test
    @DisplayName("Propiedad vacía: el guard bloquea")
    void guardBloquea() {
        assertThat(environment.containsProperty(BootstrapDatasourceGuard.EXPECTED_SCHEMA_PROPERTY)).isTrue();
        assertThatThrownBy(guard::assertExpectedSchema)
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("vacía");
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
