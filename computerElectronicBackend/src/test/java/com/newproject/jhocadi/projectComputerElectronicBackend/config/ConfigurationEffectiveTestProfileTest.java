package com.newproject.jhocadi.projectComputerElectronicBackend.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ActiveProfiles;

import com.newproject.jhocadi.projectComputerElectronicBackend.security.SecurityConfig;

@SpringBootTest
@ActiveProfiles("test")
class ConfigurationEffectiveTestProfileTest {

    @Autowired
    private Environment env;
    @Autowired
    private ApplicationContext context;

    @Test
    @DisplayName("Perfil test: sin solarfishdb; SecurityFilterChain + BCrypt; sql.init=never")
    void perfilTestSeguroYWebSecurityActiva() {
        assertThat(env.getProperty("spring.datasource.url")).doesNotContain("solarfishdb");
        assertThat(env.getProperty("spring.sql.init.mode")).isEqualTo("never");
        assertThat(context.getBeanNamesForType(SecurityFilterChain.class)).isNotEmpty();
        assertThat(context.getBeanNamesForType(SecurityConfig.class)).isNotEmpty();
        assertThat(context.getBean(BCryptPasswordEncoder.class)).isNotNull();
    }
}
