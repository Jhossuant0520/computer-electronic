package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = "app.bootstrap.expected-schema=ce_test")
class BootstrapExpectedSchemaMatchContextTest extends AbstractBootstrapSchemaContextTest {

    @Test
    @DisplayName("Propiedad = schema real (H2 ce_test): el guard del contexto permite")
    void guardPermite() {
        assertThat(environment.getProperty(BootstrapDatasourceGuard.EXPECTED_SCHEMA_PROPERTY))
            .isEqualTo("ce_test");
        assertThatCode(guard::assertExpectedSchema).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Runner: pasa el guard y llega a resolver credenciales (sin credenciales: FAILED)")
    void runnerLlegaACredenciales() {
        verify(credentialSource).resolve();
        verifyNoInteractions(bootstrapAdminService);
        assertThat(runner.lastResult.status()).isEqualTo(BootstrapAdminResult.Status.FAILED);
        assertThat(runner.lastResult.message()).contains("Sin credenciales");
    }
}
