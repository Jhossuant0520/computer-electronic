package com.newproject.jhocadi.projectComputerElectronicBackend.service.AcessService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.newproject.jhocadi.projectComputerElectronicBackend.dtos.AccesDtos.RegistroRequestDTO;
import com.newproject.jhocadi.projectComputerElectronicBackend.model.AccesModel.modelRolUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.model.AccesModel.modelUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.repository.AccesRepo.repositoryRolUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.repository.AccesRepo.repositoryUsuario;

@ExtendWith(MockitoExtension.class)
class ServiceUsuarioRegistroEmailTest {

    @Mock
    private repositoryUsuario usuarioRepo;
    @Mock
    private repositoryRolUsuario rolRepo;
    @Mock
    private EmailService emailService;
    @Mock
    private FotoPerfilService fotoPerfilService;

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private serviceUsuario service;

    private modelRolUsuario rolUsuario;

    @BeforeEach
    void setUp() {
        service = new serviceUsuario(
            usuarioRepo, rolRepo, passwordEncoder, emailService, fotoPerfilService);
        ReflectionTestUtils.setField(service, "emailFailOpen", false);

        rolUsuario = new modelRolUsuario();
        rolUsuario.setIdRol(2);
        rolUsuario.setNombreRol("USUARIO");
    }

    private RegistroRequestDTO dto() {
        RegistroRequestDTO dto = new RegistroRequestDTO();
        dto.setNombreUsuario("nuevo_user");
        dto.setEmail("nuevo@example.com");
        dto.setPasswordUsuario("SecretPass1!");
        return dto;
    }

    private void stubNuevoUsuario() {
        when(usuarioRepo.findByNombreUsuario(anyString())).thenReturn(Optional.empty());
        when(usuarioRepo.findByEmail(anyString())).thenReturn(Optional.empty());
        when(rolRepo.findById(2)).thenReturn(Optional.of(rolUsuario));
        when(usuarioRepo.save(any(modelUsuario.class))).thenAnswer(inv -> {
            modelUsuario u = inv.getArgument(0);
            if (u.getIdUsuario() == null) {
                u.setIdUsuario(42);
            }
            return u;
        });
    }

    @Test
    @DisplayName("SMTP OK: cuenta queda pendiente de verificación con token")
    void smtpExitosoMantienePendiente() {
        stubNuevoUsuario();
        when(emailService.enviarEmailVerificacion(eq("nuevo@example.com"), anyString())).thenReturn(true);

        modelUsuario creado = service.registrarUsuario(dto());

        assertThat(creado.isEmailVerificado()).isFalse();
        assertThat(creado.getTokenVerificacion()).isNotBlank();
        assertThat(creado.getTokenVerificacionExpiracion()).isNotNull();
        verify(emailService).enviarEmailVerificacion(eq("nuevo@example.com"), anyString());
    }

    @Test
    @DisplayName("SMTP sin éxito (false): fail-closed no verifica la cuenta")
    void smtpFalloNoVerifica() {
        stubNuevoUsuario();
        when(emailService.enviarEmailVerificacion(anyString(), anyString())).thenReturn(false);

        modelUsuario creado = service.registrarUsuario(dto());

        assertThat(creado.isEmailVerificado()).isFalse();
        assertThat(creado.getTokenVerificacion()).isNotBlank();
        // un solo save de alta; no segundo save que limpie token / marque verificado
        verify(usuarioRepo).save(any(modelUsuario.class));
    }

    @Test
    @DisplayName("fail-open=true (solo dev controlado): sí marca verificado si SMTP falla")
    void failOpenMarcaVerificado() {
        ReflectionTestUtils.setField(service, "emailFailOpen", true);
        stubNuevoUsuario();
        when(emailService.enviarEmailVerificacion(anyString(), anyString())).thenReturn(false);

        modelUsuario creado = service.registrarUsuario(dto());

        assertThat(creado.isEmailVerificado()).isTrue();
        assertThat(creado.getTokenVerificacion()).isNull();
    }

    @Test
    @DisplayName("reenvío: rota token (invalida el anterior) e intenta SMTP")
    void reenvioInvalidaTokenAnterior() {
        modelUsuario usr = modelUsuario.builder()
            .idUsuario(7)
            .nombreUsuario("pendiente")
            .email("pendiente@example.com")
            .passwordUsuario("hash")
            .activo(true)
            .emailVerificado(false)
            .tokenVerificacion("token-viejo")
            .rol(rolUsuario)
            .build();

        when(usuarioRepo.save(any(modelUsuario.class))).thenAnswer(inv -> inv.getArgument(0));
        when(emailService.enviarEmailVerificacion(eq("pendiente@example.com"), anyString())).thenReturn(true);

        boolean ok = service.regenerarYReenviarVerificacion(usr);

        assertThat(ok).isTrue();
        ArgumentCaptor<modelUsuario> captor = ArgumentCaptor.forClass(modelUsuario.class);
        verify(usuarioRepo).save(captor.capture());
        modelUsuario guardado = captor.getValue();
        assertThat(guardado.getTokenVerificacion()).isNotEqualTo("token-viejo");
        assertThat(guardado.getTokenVerificacion()).isNotBlank();
        assertThat(guardado.getTokenVerificacionExpiracion()).isNotNull();
        verify(emailService).enviarEmailVerificacion(eq("pendiente@example.com"), eq(guardado.getTokenVerificacion()));
    }

    @Test
    @DisplayName("reenvío con SMTP fallido: token ya rotado, cuenta sigue pendiente")
    void reenvioSmtpFalloMantienePendiente() {
        modelUsuario usr = modelUsuario.builder()
            .idUsuario(8)
            .nombreUsuario("pendiente2")
            .email("pendiente2@example.com")
            .passwordUsuario("hash")
            .activo(true)
            .emailVerificado(false)
            .tokenVerificacion("token-viejo")
            .rol(rolUsuario)
            .build();

        when(usuarioRepo.save(any(modelUsuario.class))).thenAnswer(inv -> inv.getArgument(0));
        when(emailService.enviarEmailVerificacion(anyString(), anyString())).thenReturn(false);

        assertThat(service.regenerarYReenviarVerificacion(usr)).isFalse();
        assertThat(usr.isEmailVerificado()).isFalse();
        assertThat(usr.getTokenVerificacion()).isNotEqualTo("token-viejo");
        verify(emailService).enviarEmailVerificacion(anyString(), anyString());
        verify(emailService, never()).enviarEmailVerificacion(anyString(), eq("token-viejo"));
    }
}
