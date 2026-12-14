package com.newproject.jhocadi.projectComputerElectronicBackend.controller.AccesController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import com.newproject.jhocadi.projectComputerElectronicBackend.dtos.AccesDtos.LoginRequestDTO;
import com.newproject.jhocadi.projectComputerElectronicBackend.dtos.AccesDtos.RegistroRequestDTO;
import com.newproject.jhocadi.projectComputerElectronicBackend.model.AccesModel.modelUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.repository.AccesRepo.repositoryUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.security.AuthRateLimiter;
import com.newproject.jhocadi.projectComputerElectronicBackend.security.ClientIpResolver;
import com.newproject.jhocadi.projectComputerElectronicBackend.security.JwtUtil;
import com.newproject.jhocadi.projectComputerElectronicBackend.service.AcessService.serviceUsuario;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class controllerUsuarioLogin {

    private static final Logger logger = LoggerFactory.getLogger(controllerUsuarioLogin.class);
    private static final String MENSAJE_REENVIO_GENERICO = "Si el email existe, recibirás un nuevo enlace.";

    private final serviceUsuario service;
    private final repositoryUsuario usuarioRepo;
    private final JwtUtil jwtUtil;
    private final AuthRateLimiter authRateLimiter;
    private final ClientIpResolver clientIpResolver;

    @PostMapping("/login")
    public ResponseEntity<?> login(
            @RequestBody LoginRequestDTO loginDTO,
            HttpServletRequest httpRequest) {
        authRateLimiter.checkLogin(clientIpResolver.resolve(httpRequest));

        java.util.Optional<modelUsuario> optionalUsuario = service.validarCredenciales(
            loginDTO.getNombreUsuario(),
            loginDTO.getPasswordUsuario()
        );

        if (optionalUsuario.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Credenciales inválidas");
        }

        modelUsuario usuario = optionalUsuario.get();
        if (!usuario.isEmailVerificado()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(
                    "Debes verificar tu email antes de iniciar sesión."
            );
        }
        String rol = usuario.getRol() != null ? usuario.getRol().getNombreRol() : "USUARIO";
        String token = jwtUtil.generateToken(usuario.getNombreUsuario(), rol);

       usuario.setUltimoLogin(LocalDateTime.now());
       service.actualizarUltimoLogin(usuario);

        return ResponseEntity.ok().body(Map.of(
            "token", token,
            "usuario", usuario.getNombreUsuario(),
            "rol", usuario.getRol().getNombreRol()
        ));
    }

    @PostMapping("/registro")
    public ResponseEntity<?> registro(
            @Valid @RequestBody RegistroRequestDTO dto,
            HttpServletRequest httpRequest) {
        authRateLimiter.checkRegistro(clientIpResolver.resolve(httpRequest));
        service.registrarUsuario(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(
                Map.of("mensaje", "Registro exitoso. Revisa tu correo para verificar tu cuenta.")
        );
    }

    @GetMapping("/verificar-email")
    public ResponseEntity<?> verificarEmail(@RequestParam String token) {
        java.util.Optional<modelUsuario> optionalUsuario = usuarioRepo.findByTokenVerificacion(token);

        if (optionalUsuario.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(
                    Map.of("mensaje", "Token inválido o expirado")
            );
        }

        modelUsuario usuario = optionalUsuario.get();
        if (usuario.getTokenVerificacionExpiracion() != null
                && usuario.getTokenVerificacionExpiracion().isBefore(LocalDateTime.now())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
                    Map.of("mensaje", "El enlace de verificación ha expirado. Solicita uno nuevo.")
            );
        }

        usuario.setEmailVerificado(true);
        usuario.setTokenVerificacion(null);
        usuario.setTokenVerificacionExpiracion(null);
        usuarioRepo.save(usuario);

        return ResponseEntity.ok().body(
                Map.of("mensaje", "Email verificado correctamente. Ya puedes iniciar sesión.")
        );
    }

    @PostMapping("/reenviar-verificacion")
    public ResponseEntity<?> reenviarVerificacion(
            @RequestBody Map<String, String> body,
            HttpServletRequest httpRequest) {
        // Límite por IP antes de lookup/envío; no depende del email (manipulable).
        authRateLimiter.checkReenviarVerificacion(clientIpResolver.resolve(httpRequest));

        String email = body != null ? body.get("email") : null;

        if (email == null || email.isBlank()) {
            return ResponseEntity.ok().body(Map.of("mensaje", MENSAJE_REENVIO_GENERICO));
        }

        Optional<modelUsuario> optUsuario = usuarioRepo.findByEmail(email);

        if (optUsuario.isEmpty()) {
            return ResponseEntity.ok().body(Map.of("mensaje", MENSAJE_REENVIO_GENERICO));
        }

        modelUsuario usr = optUsuario.get();

        if (usr.isEmailVerificado()) {
            return ResponseEntity.ok().body(Map.of("mensaje", MENSAJE_REENVIO_GENERICO));
        }

        String tokenAnterior = usr.getTokenVerificacion();
        boolean enviado = service.regenerarYReenviarVerificacion(usr);
        if (!enviado) {
            // Anti-enumeración: misma respuesta al cliente; detalle solo en logs del servicio.
            logger.warn(
                "event=resend_verification_smtp_failed userId={} hadPreviousToken={}",
                usr.getIdUsuario(),
                tokenAnterior != null && !tokenAnterior.isBlank());
        }

        return ResponseEntity.ok().body(Map.of("mensaje", MENSAJE_REENVIO_GENERICO));
    }
}
