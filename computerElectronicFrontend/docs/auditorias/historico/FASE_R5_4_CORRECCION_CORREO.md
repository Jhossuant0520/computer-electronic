# FASE R5.4 — Corrección del sistema de correo y verificación

**Fecha:** 2026-11-18  
**Proyecto:** Computer & Electronic  
**PC:** PC1 — Desarrollo  
**Base:** `computer_electronic` (sin escritura en esta fase)  
**Estado:** correcciones de código + pruebas mock · **sin bootstrap · sin marketplace · sin correos reales**

---

## 1. Archivos modificados

### Backend — código

| Archivo | Cambio |
|---------|--------|
| `service/AcessService/EmailService.java` | Enlace vía `app.frontend.base-url`; normalización de base; logs estructurados sin token |
| `service/AcessService/serviceUsuario.java` | Fail-closed en registro; `app.auth.email.fail-open` (default `false`); `regenerarYReenviarVerificacion` |
| `controller/AccesController/controllerUsuarioLogin.java` | Reenvío delega al servicio; anti-enumeración; log interno si SMTP falla |

### Backend — configuración

| Archivo | Cambio |
|---------|--------|
| `application.properties` | Documentación SMTP CE; `app.auth.email.fail-open=false` |
| `application-prod.properties` | Variables MAIL_* documentadas para cuenta corporativa CE |
| `.env.example` | Documenta MAIL_* CE; sin secretos |
| `application-local.properties.example` | Plantilla sin SOLVIX; comentarios CE |
| `application-local.properties` (gitignored) | Eliminadas credenciales heredadas SOLVIX; placeholders SMTP; conserva `ddl-auto=none` / `sql.init.mode=never` |
| `src/test/resources/application-test.properties` | `app.auth.email.fail-open=false` |

### Backend — pruebas

| Archivo | Rol |
|---------|-----|
| `EmailServiceTest.java` | URL, SMTP OK / sin credenciales / excepción |
| `ServiceUsuarioRegistroEmailTest.java` | Fail-closed, fail-open, reenvío rota token |
| `AuthEmailVerificationTest.java` | Token válido/expirado, reenvío, registro + JWT |
| `AuthEndpointRateLimitTest.java` | Aserción R5.4: registro no auto-verifica |

### Documentación

| Archivo | Rol |
|---------|-----|
| `docs/auditorias/FASE_R5_4_CORRECCION_CORREO.md` | Este informe |

**No modificados:** entidades solares, bootstrap, marketplace, `computer_electronic` / `solarfishdb`, PC2, Cloudflare.

---

## 2. Problemas corregidos

| Problema R5.3 | Corrección R5.4 |
|---------------|-----------------|
| Enlace hardcodeado `localhost:4200` | `construirUrlVerificacion` usa `app.frontend.base-url` (+ path `/verificar-email/{token}`) |
| Fallo SMTP → `email_verificado=true` | Fail-closed por defecto: cuenta pendiente + token vigente |
| Mensaje de log “modo desarrollo” al fallar SMTP | Eventos estructurados (`email_verification_failed`, `registration_email_failed`) |
| Reenvío sin rotación centralizada / sin log de fallo | `regenerarYReenviarVerificacion` rota token e intenta envío; fallo solo en logs |
| Credenciales SOLVIX en local como implícitas | Removidas del local; docs piden cuenta corporativa CE |
| Tokens en riesgo de log | No se registran tokens en logs |

---

## 3. Decisiones técnicas

1. **Fail-closed default** (`app.auth.email.fail-open=false`). Un envío fallido no equivale a verificación.  
2. **Fail-open opcional** solo si un operador lo activa explícitamente en desarrollo controlado; documentado como no usable en TEST/prod.  
3. **Cuenta pendiente si falla el correo:** se conserva el usuario con token para permitir `reenviar-verificacion` (evita rollback que impediría el reenvío).  
4. **Anti-enumeración intacta:** respuesta genérica en reenvío aunque SMTP falle.  
5. **Remitente:** `spring.mail.username` / `MAIL_USERNAME` — el operador debe fijar la cuenta corporativa CE; no se inventaron credenciales.  
6. **Sin correos reales** en esta fase: validación con `JavaMailSender` mock / unit tests.

---

## 4. Pruebas ejecutadas y resultados

Comando (PC1):

```text
mvn -q "-Dtest=EmailServiceTest,ServiceUsuarioRegistroEmailTest,AuthEmailVerificationTest,AuthEndpointRateLimitTest,JwtAuthFilterTest,AuthRateLimiterTest" test
```

**Resultado:** `exit code 0` (OK).

Clases R5.4 enfocadas (re-ejecución final):  
`EmailServiceTest` 6/0 · `ServiceUsuarioRegistroEmailTest` 5/0 · `AuthEmailVerificationTest` 5/0 (sin skipped).

| # | Caso | Resultado |
|---|------|-----------|
| 1 | SMTP exitoso (mock): se envía correo | OK (`EmailServiceTest`, `AuthEmailVerificationTest`) |
| 2 | Sin credenciales/remitente: no verifica | OK |
| 3 | Excepción SMTP: no verifica | OK |
| 4 | Token válido → verifica + login JWT | OK |
| 5 | Token expirado → 400 | OK |
| 6 | Reenvío invalida token anterior | OK |
| 7 | URL usa `app.frontend.base-url` | OK (TEST y local) |
| 8 | Rate limiting auth | OK (`AuthEndpointRateLimitTest`, `AuthRateLimiterTest`) |
| 9 | Anti-enumeración reenvío | OK |
| 10 | Regresión login/JWT | OK (`AuthEmailVerificationTest`, `JwtAuthFilterTest`) |

No se enviaron correos reales (sin autorización).

---

## 5. Configuración requerida para SMTP

### Variables

| Variable | Uso |
|----------|-----|
| `MAIL_HOST` | Default `smtp.gmail.com` |
| `MAIL_PORT` | Default `587` (STARTTLS) |
| `MAIL_USERNAME` | **Cuenta corporativa Computer & Electronic** (remitente) |
| `MAIL_PASSWORD` | App Password / secreto SMTP (**no versionar**) |
| `app.frontend.base-url` | Base de enlaces de verificación (local `http://localhost:4200` o TEST público) |
| `app.auth.email.fail-open` | Debe ser `false` salvo lab local explícito |

### Pendiente del operador

Definir y cargar **`MAIL_USERNAME` / `MAIL_PASSWORD`** de la cuenta corporativa CE (o completar `application-local.properties` gitignored).  
R5.4 **no** inventó ni rotó credenciales Gmail.

### Identidad del remitente

Tras configurar la cuenta CE, el `From` del correo será ese `MAIL_USERNAME`. Verificar en Gmail que la cuenta permita SMTP con App Password.

---

## 6. Riesgos pendientes

| Riesgo | Estado |
|--------|--------|
| SMTP corporativo aún no configurado en PC1 | Bloquea envíos reales hasta que el operador defina `MAIL_*` |
| Registro público sigue habilitado en API/UI | Fuera de alcance R5.4 (modo exclusivo / bootstrap → fases siguientes) |
| Alta admin sigue sin invitación por correo | Pendiente diseño R5.3 etapa exclusiva |
| Sin prueba de correo real end-to-end | Requiere autorización explícita |
| Bootstrap del primer ADMIN | No implementado (según restricción) |
| Discrepancia 401/404 consulta OT (`/error`) | Pendiente R5.2 / hardening posterior |

---

## 7. Criterio de finalización

- Fallo de correo **no** verifica automáticamente cuentas (fail-closed).  
- Enlaces de verificación se generan con `app.frontend.base-url`.  
- Reenvío rota tokens y no filtra existencia de cuentas al cliente.  
- Pruebas mock obligatorias en verde.  
- Sin bootstrap, sin marketplace, sin escritura en BD de negocio.

**Fin de FASE R5.4 — esperando autorización para bootstrap u otras fases.**
