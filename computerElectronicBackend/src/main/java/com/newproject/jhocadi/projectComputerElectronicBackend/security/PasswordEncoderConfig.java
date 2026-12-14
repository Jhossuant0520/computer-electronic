package com.newproject.jhocadi.projectComputerElectronicBackend.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * Beans criptográficos compartidos (web y no-web).
 * Separados de {@link SecurityConfig} para que el perfil {@code bootstrap}
 * ({@code spring.main.web-application-type=none}) pueda hashear contraseñas
 * sin construir {@code SecurityFilterChain}/{@code HttpSecurity}.
 */
@Configuration
public class PasswordEncoderConfig {

    @Bean
    public BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
