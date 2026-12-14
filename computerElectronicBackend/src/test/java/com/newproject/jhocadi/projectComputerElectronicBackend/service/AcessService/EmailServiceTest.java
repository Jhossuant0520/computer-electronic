package com.newproject.jhocadi.projectComputerElectronicBackend.service.AcessService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class EmailServiceTest {

    @Mock
    private JavaMailSender mailSender;

    private EmailService emailService;

    @BeforeEach
    void setUp() {
        emailService = new EmailService(mailSender);
        ReflectionTestUtils.setField(emailService, "remitente", "soporte@computerelectronic.local");
        ReflectionTestUtils.setField(emailService, "frontendBaseUrl", "https://test.computerelectroniccentersas.com");
        ReflectionTestUtils.setField(emailService, "companyName", "Computer & Electronic");
    }

    @Test
    @DisplayName("URL de verificación usa app.frontend.base-url sin slash final duplicado")
    void construyeUrlConBaseConfigurada() {
        ReflectionTestUtils.setField(emailService, "frontendBaseUrl", "https://test.computerelectroniccentersas.com/");
        String url = emailService.construirUrlVerificacion("tok-abc");
        assertThat(url).isEqualTo("https://test.computerelectroniccentersas.com/verificar-email/tok-abc");
        assertThat(url).doesNotContain("localhost:4200");
    }

    @Test
    @DisplayName("URL local usa base localhost cuando así se configura")
    void construyeUrlLocal() {
        ReflectionTestUtils.setField(emailService, "frontendBaseUrl", "http://localhost:4200");
        assertThat(emailService.construirUrlVerificacion("t1"))
            .isEqualTo("http://localhost:4200/verificar-email/t1");
    }

    @Test
    @DisplayName("SMTP exitoso: envía correo con enlace basado en base-url")
    void smtpExitoso() {
        boolean ok = emailService.enviarEmailVerificacion("user@example.com", "secret-token");
        assertThat(ok).isTrue();

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        SimpleMailMessage msg = captor.getValue();
        assertThat(msg.getTo()).containsExactly("user@example.com");
        assertThat(msg.getFrom()).isEqualTo("soporte@computerelectronic.local");
        assertThat(msg.getText()).contains("https://test.computerelectroniccentersas.com/verificar-email/secret-token");
        assertThat(msg.getText()).doesNotContain("localhost:4200");
    }

    @Test
    @DisplayName("Sin credenciales/remitente: no envía y retorna false")
    void sinCredenciales() {
        ReflectionTestUtils.setField(emailService, "remitente", "  ");
        assertThat(emailService.enviarEmailVerificacion("user@example.com", "tok")).isFalse();
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    @DisplayName("Excepción SMTP: retorna false")
    void smtpExcepcion() {
        doThrow(new MailSendException("boom")).when(mailSender).send(any(SimpleMailMessage.class));
        assertThat(emailService.enviarEmailVerificacion("user@example.com", "tok")).isFalse();
    }

    @Test
    @DisplayName("normalizarBaseUrl elimina barras finales")
    void normalizaBase() {
        assertThat(EmailService.normalizarBaseUrl("http://localhost:4200///"))
            .isEqualTo("http://localhost:4200");
        assertThat(EmailService.normalizarBaseUrl(null)).isEqualTo("http://localhost:4200");
    }
}
