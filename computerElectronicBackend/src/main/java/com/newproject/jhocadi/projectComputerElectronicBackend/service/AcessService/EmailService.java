package com.newproject.jhocadi.projectComputerElectronicBackend.service.AcessService;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class EmailService {

    private static final Logger logger = LoggerFactory.getLogger(EmailService.class);
    private static final String VERIFICACION_PATH = "/verificar-email/";

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username:}")
    private String remitente;

    @Value("${app.frontend.base-url:http://localhost:4200}")
    private String frontendBaseUrl;

    @Value("${app.company.name:Computer & Electronic}")
    private String companyName;

    /**
     * Envía el correo de verificación. Nunca registra el token en logs.
     *
     * @return {@code true} si el SMTP aceptó el mensaje; {@code false} si faltan
     *         datos, no hay remitente o falla el transporte.
     */
    public boolean enviarEmailVerificacion(String destinatario, String token) {
        if (!StringUtils.hasText(destinatario) || !StringUtils.hasText(token)) {
            logger.warn("event=email_verification_skip reason=missing_recipient_or_token");
            return false;
        }

        if (!StringUtils.hasText(remitente) || mailSender == null) {
            logger.warn("event=email_verification_skip reason=smtp_not_configured");
            return false;
        }

        String enlace = construirUrlVerificacion(token);
        String marca = StringUtils.hasText(companyName) ? companyName.trim() : "Computer & Electronic";

        try {
            SimpleMailMessage mensaje = new SimpleMailMessage();
            mensaje.setFrom(remitente.trim());
            mensaje.setTo(destinatario.trim());
            mensaje.setSubject("Verifica tu cuenta en " + marca);
            mensaje.setText(
                    "¡Hola!\n\n" +
                    "Gracias por registrarte en " + marca + ". Para activar tu cuenta, haz clic en el siguiente enlace:\n\n" +
                    enlace + "\n\n" +
                    "Este enlace expira en 24 horas. Si no creaste esta cuenta, puedes ignorar este correo.\n\n" +
                    "¡Saludos!"
            );

            mailSender.send(mensaje);
            logger.info("event=email_verification_sent recipient={}", destinatario.trim());
            return true;
        } catch (MailException e) {
            logger.error(
                "event=email_verification_failed recipient={} reason={}",
                destinatario.trim(),
                e.getClass().getSimpleName(),
                e);
            return false;
        }
    }

    /**
     * Construye la URL pública de verificación a partir de {@code app.frontend.base-url}.
     * No registra el token.
     */
    public String construirUrlVerificacion(String token) {
        String base = normalizarBaseUrl(frontendBaseUrl);
        return base + VERIFICACION_PATH + token;
    }

    static String normalizarBaseUrl(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "http://localhost:4200";
        }
        String base = raw.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base;
    }
}
