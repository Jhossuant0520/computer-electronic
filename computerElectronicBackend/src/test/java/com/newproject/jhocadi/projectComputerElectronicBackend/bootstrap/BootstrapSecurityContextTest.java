package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.ApplicationContext;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ActiveProfiles;

/**
 * Perfil {@code bootstrap} con {@code web-application-type=none}:
 * no debe exigir {@code HttpSecurity}/{@code SecurityFilterChain},
 * pero sí {@code BCryptPasswordEncoder} y {@link BootstrapAdminService}.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = {
        "spring.main.web-application-type=none",
        "app.bootstrap.exit-process=false"
    })
@ActiveProfiles({"test", "bootstrap"})
class BootstrapSecurityContextTest {

    @MockBean
    private BootstrapAdminRunner bootstrapAdminRunner;

    @Autowired
    private ApplicationContext context;

    @Test
    @DisplayName("bootstrap/no-web: contexto arranca sin SecurityFilterChain")
    void sinSecurityFilterChain() {
        assertThat(context.getBeanNamesForType(SecurityFilterChain.class)).isEmpty();
        assertThat(context.getBeanNamesForType(
            com.newproject.jhocadi.projectComputerElectronicBackend.security.SecurityConfig.class))
            .isEmpty();
    }

    @Test
    @DisplayName("bootstrap/no-web: PasswordEncoder disponible")
    void passwordEncoderDisponible() {
        BCryptPasswordEncoder encoder = context.getBean(BCryptPasswordEncoder.class);
        assertThat(encoder).isNotNull();
        assertThat(encoder.encode("SecretPass1!")).startsWith("$2");
    }

    @Test
    @DisplayName("bootstrap/no-web: BootstrapAdminService se construye")
    void bootstrapAdminServiceDisponible() {
        assertThat(context.getBean(BootstrapAdminService.class)).isNotNull();
        assertThat(context.getBean(BootstrapDatasourceGuard.class)).isNotNull();
        assertThat(context.getBean(BootstrapAdminCredentialSource.class)).isNotNull();
    }
}
