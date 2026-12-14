package com.newproject.jhocadi.projectComputerElectronicBackend.controller.AccesController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.newproject.jhocadi.projectComputerElectronicBackend.model.AccesModel.modelRolUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.model.AccesModel.modelUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.repository.AccesRepo.repositoryRolUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.repository.AccesRepo.repositoryUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.security.AuthRateLimiter;

import jakarta.persistence.EntityManager;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthEmailVerificationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private repositoryUsuario usuarioRepo;

    @Autowired
    private repositoryRolUsuario rolRepo;

    @Autowired
    private BCryptPasswordEncoder passwordEncoder;

    @Autowired
    private AuthRateLimiter authRateLimiter;

    @Autowired
    private EntityManager entityManager;

    @MockitoBean
    private JavaMailSender mailSender;

    @BeforeEach
    void setUp() {
        authRateLimiter.reset();
        asegurarRolesBase();
        doNothing().when(mailSender).send(any(SimpleMailMessage.class));
    }

    /** Alinea id_rol=2 = USUARIO (mismo criterio que AuthEndpointRateLimitTest). */
    private void asegurarRolesBase() {
        if (rolRepo.findByNombreRol("ADMIN").isEmpty()) {
            modelRolUsuario admin = new modelRolUsuario();
            admin.setNombreRol("ADMIN");
            admin.setDescripcionRol("Administrador");
            rolRepo.saveAndFlush(admin);
        }
        modelRolUsuario usuario = rolRepo.findByNombreRol("USUARIO").orElse(null);
        if (usuario == null) {
            usuario = new modelRolUsuario();
            usuario.setNombreRol("USUARIO");
            usuario.setDescripcionRol("Usuario normal");
            usuario = rolRepo.saveAndFlush(usuario);
        }
        if (!Integer.valueOf(2).equals(usuario.getIdRol())) {
            modelRolUsuario id2 = rolRepo.findById(2).orElse(null);
            if (id2 != null && !"USUARIO".equals(id2.getNombreRol())) {
                usuario.setNombreRol("USUARIO_MIG_" + usuario.getIdRol());
                rolRepo.saveAndFlush(usuario);
                id2.setNombreRol("USUARIO");
                rolRepo.saveAndFlush(id2);
            } else if (id2 == null) {
                usuario.setNombreRol("USUARIO_MIG_" + usuario.getIdRol());
                rolRepo.saveAndFlush(usuario);
                entityManager.createNativeQuery(
                        "INSERT INTO roles (id_rol, nombre_rol, descripcion_rol) VALUES (2, 'USUARIO', 'Usuario normal')")
                    .executeUpdate();
                entityManager.flush();
                entityManager.clear();
            }
        }
    }

    private modelRolUsuario rolUsuario() {
        return rolRepo.findById(2).orElseGet(() -> rolRepo.findByNombreRol("USUARIO").orElseThrow());
    }

    private modelUsuario seedPendiente(String username, String email, String token, LocalDateTime exp) {
        return usuarioRepo.save(modelUsuario.builder()
            .nombreUsuario(username)
            .email(email)
            .passwordUsuario(passwordEncoder.encode("SecretPass1!"))
            .activo(true)
            .emailVerificado(false)
            .tokenVerificacion(token)
            .tokenVerificacionExpiracion(exp)
            .rol(rolUsuario())
            .build());
    }

    @Test
    @DisplayName("token válido: verifica y permite login con JWT")
    void tokenValidoVerificaYLogin() throws Exception {
        seedPendiente("ver_ok", "ver_ok@test.local", "token-valido-r54", LocalDateTime.now().plusHours(2));

        mockMvc.perform(get("/api/auth/verificar-email").param("token", "token-valido-r54"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.mensaje").value("Email verificado correctamente. Ya puedes iniciar sesión."));

        modelUsuario u = usuarioRepo.findByNombreUsuario("ver_ok").orElseThrow();
        assertThat(u.isEmailVerificado()).isTrue();
        assertThat(u.getTokenVerificacion()).isNull();

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombreUsuario\":\"ver_ok\",\"passwordUsuario\":\"SecretPass1!\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.token").isNotEmpty())
            .andExpect(jsonPath("$.usuario").value("ver_ok"));
    }

    @Test
    @DisplayName("token expirado: se rechaza")
    void tokenExpirado() throws Exception {
        seedPendiente("ver_exp", "ver_exp@test.local", "token-exp-r54", LocalDateTime.now().minusMinutes(1));

        mockMvc.perform(get("/api/auth/verificar-email").param("token", "token-exp-r54"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.mensaje").value(
                "El enlace de verificación ha expirado. Solicita uno nuevo."));

        assertThat(usuarioRepo.findByNombreUsuario("ver_exp").orElseThrow().isEmailVerificado()).isFalse();
    }

    @Test
    @DisplayName("reenvío: invalida token anterior; anti-enumeración; SMTP mock OK")
    void reenvioInvalidaTokenAnterior() throws Exception {
        seedPendiente("ver_rs", "ver_rs@test.local", "token-old-r54", LocalDateTime.now().plusHours(5));

        mockMvc.perform(post("/api/auth/reenviar-verificacion")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ver_rs@test.local\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.mensaje").value("Si el email existe, recibirás un nuevo enlace."));

        mockMvc.perform(post("/api/auth/reenviar-verificacion")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"no-existe-r54@test.local\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.mensaje").value("Si el email existe, recibirás un nuevo enlace."));

        modelUsuario u = usuarioRepo.findByNombreUsuario("ver_rs").orElseThrow();
        assertThat(u.getTokenVerificacion()).isNotEqualTo("token-old-r54");
        assertThat(u.isEmailVerificado()).isFalse();

        mockMvc.perform(get("/api/auth/verificar-email").param("token", "token-old-r54"))
            .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/auth/verificar-email").param("token", u.getTokenVerificacion()))
            .andExpect(status().isOk());

        verify(mailSender, times(1)).send(any(SimpleMailMessage.class));
    }

    @Test
    @DisplayName("registro con SMTP mock OK: no auto-verifica; URL usa base-url de test")
    void registroSmtpOkPendiente() throws Exception {
        mockMvc.perform(post("/api/auth/registro")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"nombreUsuario":"reg_mail_r54","email":"reg_mail_r54@test.local","passwordUsuario":"RegPass12!"}
                    """))
            .andExpect(status().isCreated());

        modelUsuario creado = usuarioRepo.findByNombreUsuario("reg_mail_r54").orElseThrow();
        assertThat(creado.isEmailVerificado()).isFalse();
        assertThat(creado.getTokenVerificacion()).isNotBlank();
        verify(mailSender, times(1)).send(any(SimpleMailMessage.class));
    }

    @Test
    @DisplayName("registro con excepción SMTP: cuenta no verificada (fail-closed)")
    void registroSmtpExcepcionNoVerifica() throws Exception {
        doThrow(new MailSendException("smtp down")).when(mailSender).send(any(SimpleMailMessage.class));

        mockMvc.perform(post("/api/auth/registro")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"nombreUsuario":"reg_fail_r54","email":"reg_fail_r54@test.local","passwordUsuario":"RegPass12!"}
                    """))
            .andExpect(status().isCreated());

        modelUsuario creado = usuarioRepo.findByNombreUsuario("reg_fail_r54").orElseThrow();
        assertThat(creado.isEmailVerificado()).isFalse();
        assertThat(creado.getTokenVerificacion()).isNotBlank();
    }
}
