package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap.BootstrapDatasourceGuard.BootstrapDatasourceException;

@TestPropertySource(properties = "app.bootstrap.expected-schema=otro_esquema")
class BootstrapExpectedSchemaMismatchContextTest extends AbstractBootstrapSchemaContextTest {

    @Test
    @DisplayName("Propiedad distinta del schema real: el guard bloquea")
    void guardBloquea() {
        assertThatThrownBy(guard::assertExpectedSchema)
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("otro_esquema");
    }

    @Test
    @DisplayName("Runner: FAILED (código 1) antes de resolver credenciales y sin llamar al servicio")
    void runnerFailedSinCredenciales() {
        assertThat(runner.lastResult.status()).isEqualTo(BootstrapAdminResult.Status.FAILED);
        assertThat(runner.lastResult.exitCode()).isEqualTo(1);
        assertThat(runner.lastResult.message())
            .doesNotContain("jdbc:")
            .doesNotContain("h2:mem");
        verifyNoInteractions(credentialSource);
        verifyNoInteractions(bootstrapAdminService);
    }
}
