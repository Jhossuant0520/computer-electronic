package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.newproject.jhocadi.projectComputerElectronicBackend.security.SecurityConfig;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BootstrapAdminProfileIsolationTest {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Perfil test/normal: no carga beans de bootstrap")
    void bootstrapNoActivoEnArranqueNormal() {
        assertThat(context.getBeanNamesForType(BootstrapAdminRunner.class)).isEmpty();
        assertThat(context.getBeanNamesForType(BootstrapAdminService.class)).isEmpty();
        assertThat(context.getBeanNamesForType(BootstrapAdminCredentialSource.class)).isEmpty();
    }

    @Test
    @DisplayName("Perfil test/normal: SecurityFilterChain y PasswordEncoder activos")
    void seguridadWebYPasswordEncoderActivos() {
        assertThat(context.getBeanNamesForType(SecurityFilterChain.class)).isNotEmpty();
        assertThat(context.getBeanNamesForType(SecurityConfig.class)).isNotEmpty();
        assertThat(context.getBean(BCryptPasswordEncoder.class)).isNotNull();
    }

    @Test
    @DisplayName("No existe endpoint HTTP de bootstrap")
    void noExisteEndpointHttpBootstrap() throws Exception {
        mockMvc.perform(post("/api/bootstrap/admin")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/bootstrap"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/bootstrap/admin"))
            .andExpect(status().isUnauthorized());

        String[] controllers = context.getBeanNamesForAnnotation(RestController.class);
        for (String name : controllers) {
            Object bean = context.getBean(name);
            RequestMapping mapping = bean.getClass().getAnnotation(RequestMapping.class);
            if (mapping != null) {
                assertThat(Arrays.stream(mapping.value()).anyMatch(v -> v.toLowerCase().contains("bootstrap")))
                    .as("Controller %s no debe exponer bootstrap", name)
                    .isFalse();
            }
        }
    }
}
