package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.MockReset;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;

/**
 * Base de los tests de contexto del schema esperado. Arranca el perfil
 * {@code bootstrap} con H2 en memoria ({@code ce_test}) y el {@link BootstrapAdminRunner} real.
 * <p>
 * {@code spring.config.import} apunta a un archivo inexistente: ningún
 * {@code application-local.properties} local (ignorado por Git) participa.
 * Servicio y fuente de credenciales son mocks: así se comprueba hasta dónde llega el Runner.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = {
        "spring.main.web-application-type=none",
        "app.bootstrap.exit-process=false",
        "spring.config.import=optional:file:./nonexistent-ce-f62.properties"
    })
@ActiveProfiles({"test", "bootstrap"})
abstract class AbstractBootstrapSchemaContextTest {

    // reset NONE: el Runner corre al arrancar el contexto; las interacciones deben sobrevivir
    // hasta que cada test las verifique.
    @MockBean(reset = MockReset.NONE)
    protected BootstrapAdminService bootstrapAdminService;

    @MockBean(reset = MockReset.NONE)
    protected BootstrapAdminCredentialSource credentialSource;

    @Autowired
    protected BootstrapAdminRunner runner;

    @Autowired
    protected BootstrapDatasourceGuard guard;

    @Autowired
    protected Environment environment;
}
