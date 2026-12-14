# FASE R5.3 — Auditoría y diseño: autenticación, registro exclusivo y correo

**Fecha:** 2026-11-18  
**Proyecto:** Computer & Electronic  
**Base:** `computer_electronic`  
**PC:** PC1 — Desarrollo  
**Modalidad:** auditoría y diseño técnico · **sin implementación · sin escritura en BD · sin cambios de configuración**

---

## 1. Arquitectura actual de autenticación

### 1.1 Componentes

| Capa | Clase / recurso | Rol |
|------|-----------------|-----|
| Seguridad HTTP | `SecurityConfig` | JWT stateless, CORS, `permitAll` en auth/catálogo/consulta |
| Filtro | `JwtAuthFilter` | Valida Bearer; carga usuario+rol desde BD; publica `ROLE_{nombreRol}` |
| JWT | `JwtUtil` | Emite/valida token; claim `rol` solo informativo para UI |
| Rate limit | `AuthRateLimiter` | Límites en memoria para login / registro / reenvío |
| Usuarios | `modelUsuario` → tabla `usuarios` | Credenciales, flags, tokens de verificación |
| Roles | `modelRolUsuario` → tabla `roles` | Hoy: `ADMIN` (1), `USUARIO` (2) |
| Auth API | `controllerUsuarioLogin` `/api/auth` | Login, registro público, verificar, reenviar |
| Admin API | `controllerUsuario` `/api/usuarios` | CRUD con `@PreAuthorize("hasRole('ADMIN')")` |
| Roles API | `controllerRolUsuario` `/api/roles` | Listar/crear roles (ADMIN) |
| Correo | `EmailService` + `JavaMailSender` | Solo verificación de email |
| Front | `login`, `register`, `verificar-email/:token`, `solicitar-reenvio` | Flujos de acceso públicos |

No hay tabla de permisos: la autorización es **binaria por rol** (`ADMIN` vs resto) vía `@PreAuthorize("hasRole('ADMIN')")` en ~20 controladores de módulo.

### 1.2 Estado de datos (lectura)

| Recurso | `computer_electronic` |
|---------|------------------------|
| Roles | 2 (`ADMIN`, `USUARIO`) |
| Usuarios | 0 |
| Administradores | 0 |

Sin admin no hay pruebas autenticadas ni alta administrativa vía API.

### 1.3 Login (resumen)

1. Rate limit por IP.  
2. Match `username` + BCrypt sobre `password_hash`.  
3. Exige `email_verificado = true` (si no → 403).  
4. JWT + actualización de `ultimo_login`.  
5. Peticiones siguientes: autoridad real desde BD (`JwtAuthFilter`), no desde el claim del token.

---

## 2. Flujo actual de registro

### 2.1 Registro público (`POST /api/auth/registro`)

Entrada: `RegistroRequestDTO` (`nombreUsuario`, `email`, `passwordUsuario`) — **sin campo de rol**.

`serviceUsuario.registrarUsuario`:

1. Valida unicidad username/email.  
2. Asigna **siempre** `roles.id_rol = 2` (`USUARIO`).  
3. `activo=true`, `email_verificado=false`.  
4. Genera `token_verificacion` (UUID) y expiración **+24 h**.  
5. Persiste usuario.  
6. Llama `EmailService.enviarEmailVerificacion`.  
7. **Si el correo no se envía** (`false`): marca `email_verificado=true` y limpia tokens (**bypass de desarrollo**).

Front: ruta pública `/register` siempre disponible.

### 2.2 Alta administrativa (`POST /api/usuarios`)

`UsuarioAdminWriteDTO` incluye `idRol` (cualquier rol existente).  
`crearUsuarioAdmin`:

- Requiere JWT `ADMIN`.  
- BCrypt del password.  
- **`email_verificado=true` inmediato**.  
- **No envía correo** de invitación ni de verificación.  
- No hay pantalla de gestión de usuarios en el frontend CE (solo API).

### 2.3 Verificación y reenvío

| Endpoint | Auth | Comportamiento |
|----------|------|----------------|
| `GET /api/auth/verificar-email?token=` | Público | Busca token; valida expiración; marca verificado; invalida token |
| `POST /api/auth/reenviar-verificacion` | Público | Rate limit; respuesta genérica; nuevo UUID +24 h; intenta SMTP |

Front: `/verificar-email/:token` → `UserService.verificarEmail`; `/solicitar-reenvio` para reenvío.

### 2.4 Ausencias actuales

- No hay recuperación / reset de contraseña.  
- No hay flujo de “invitación” con token de alta.  
- No hay flag para desactivar registro público.  
- No hay rol `CLIENTE` ni separación marketplace vs personal interno.

---

## 3. Diagnóstico del problema SMTP

### 3.1 Configuración observada (sin secretos)

| Fuente | Evidencia |
|--------|-----------|
| `application.properties` | `MAIL_HOST` default `smtp.gmail.com`, puerto 587, STARTTLS; `MAIL_USERNAME`/`MAIL_PASSWORD` **vacíos** por defecto |
| `application-local.properties` (gitignored) | Define `spring.mail.username` (cuenta Gmail legada tipo Solvix) y password local |
| Variables de entorno `MAIL_*` en PC1 | **No** presentes en la sesión auditada |
| `.env.example` | Documenta `MAIL_*` opcionales |
| `application-prod.properties` | No fuerza mail; opcional vía env |

### 3.2 Comportamiento de `EmailService` (código)

```text
enlace hardcodeado → http://localhost:4200/verificar-email/{token}
```

- **No** usa `app.frontend.base-url` (`https://test.computerelectroniccentersas.com` en properties).  
- Si `spring.mail.username` está vacío → omite envío, log WARN, retorna `false`.  
- Si `MailException` → log ERROR, retorna `false` (registro continúa).  
- Remitente = `spring.mail.username`.

### 3.3 Evidencia en logs

Log disponible: `logs/r5_1_smoke_startup.log` (R5.1).

- **No** hay intentos de registro ni líneas `SMTP` / `No se pudo enviar el correo` / autenticación Gmail.  
- R5.1 no ejercitó el flujo de correo.

**Conclusión:** no se puede afirmar desde logs un código de error SMTP concreto (p. ej. 535 App Password). Sí hay causas **demostrables por código/configuración** que rompen o enmascaran la integración.

### 3.4 Causas demostrables (código/config)

| # | Hallazgo | Efecto |
|---|----------|--------|
| A | Enlace hardcodeado a `localhost:4200` | En cualquier entorno no local el correo, si llega, apunta al host equivocado |
| B | Fallback `email_verificado=true` si SMTP falla o no está configurado | El registro “parece exitoso” sin correo; oculta fallos SMTP; en prod mal configurado **salta la verificación** |
| C | Alta admin no envía correo | “Usuarios nuevos” por API no ejercitan SMTP ni invitación |
| D | Cuenta SMTP local con identidad legada (Solvix) | Riesgo de credenciales/App Password obsoletas o remitente no alineado a CE; **pendiente de prueba controlada** |
| E | Sin `MAIL_*` en entorno | Dependencia exclusiva del archivo local gitignored |

### 3.5 Información adicional necesaria (para cerrar causa SMTP de red/credenciales)

Con autorización en una fase posterior:

1. Reproducir un envío (registro o reenvío) con logging activo.  
2. Capturar stack `MailException` completo (sin imprimir password).  
3. Confirmar App Password vigente de la cuenta CE (no documentar el secreto).  
4. Probar enlace generado contra el front real (`app.frontend.base-url`).

---

## 4. Diagnóstico de verificación de correo

| Etapa | Estado | Problema |
|-------|--------|----------|
| Generación token | OK | UUID + expiración 24 h |
| Persistencia | OK | Columnas `token_verificacion*` en `usuarios` |
| Envío | Frágil | Depende SMTP + enlace localhost |
| Clic en enlace | Front OK en ruta | Solo correcto si el enlace apunta al front correcto |
| API verificar | OK | 404/400/200 bien modelados en controlador |
| Reenvío | Parcial | No informa fallo SMTP al operador; respuesta siempre genérica (anti-enumeración, correcta) pero silencia errores operativos en logs si no se revisan |
| Bypass SMTP fail | **Crítico** | Usuario queda verificado sin abrir el correo |

**Problema de “integración de usuarios nuevos” (síntesis):**  
Hoy conviven tres caminos inconsistentes: (1) registro público con verificación real solo si SMTP funciona y el enlace es usable; (2) registro público que **auto-verifica** si el correo falla; (3) alta admin que **no usa correo**. Eso explica registros que “entran” sin mail, o enlaces inútiles fuera de localhost, sin que los logs de R5.1 muestren aún el error SMTP de transporte.

---

## 5. Diseño de registro exclusivo (modalidad actual ERP)

### 5.1 Objetivos

- Solo administradores crean usuarios internos.  
- Alta por defecto con rol **`USUARIO`**.  
- Solo un **ADMIN** puede promover a `ADMIN`.  
- Registro público **deshabilitado** por configuración.  
- Verificación / invitación por correo **obligatoria y sin bypass** en perfiles no-dev.  
- Reenvío de verificación/invitación disponible.

### 5.2 Propuesta de configuración

```properties
# Modo ERP privado (default recomendado ahora)
app.auth.registration.mode=EXCLUSIVE
# EXCLUSIVE | MARKETPLACE | BOTH (futuro)

app.auth.public-registration.enabled=false
app.auth.invite.enabled=true
app.auth.email.verification.required=true
app.auth.email.fail-open=false
# fail-open=true solo en perfil local explícito de desarrollo
```

### 5.3 Flujos

**A. Invitación / alta por admin (principal)**

1. ADMIN autenticado → `POST /api/usuarios` (o endpoint `…/invitar`).  
2. Servidor fuerza `idRol=USUARIO` por defecto; aceptar `ADMIN` solo si el caller es ADMIN y pasa política (p. ej. confirmación explícita).  
3. Generar token de verificación **o** token de “activar cuenta / definir contraseña”.  
4. Enviar correo con enlace basado en `app.frontend.base-url`.  
5. Usuario no puede login hasta verificar (o activar).  
6. Opcional: password temporal de un solo uso vs “definir password en el enlace”.

**B. Registro público**

- Con `public-registration.enabled=false`: `POST /api/auth/registro` → **403/404**; ocultar `/register` en front.

**C. Reenvío**

- Mantener `reenviar-verificacion` para no verificados.  
- Añadir reenvío de invitación admin (mismo rate limit / anti-enumeración).

### 5.4 Reglas de rol

- Lista blanca servidor: solo `USUARIO` | `ADMIN` (y luego `CLIENTE` en marketplace).  
- Público **nunca** elige rol.  
- Promoción a `ADMIN` solo vía API admin autenticada.

---

## 6. Diseño de registro público futuro (marketplace)

### 6.1 Principios

- Independiente del alta de personal interno.  
- Flag separado, p. ej. `app.auth.marketplace-registration.enabled=true`.  
- Rol dedicado **`CLIENTE`** (sin `ROLE_ADMIN`, sin APIs de panel).  
- Endpoint distinto: p. ej. `POST /api/auth/registro-cliente`.  
- UI marketplace futura (no construir ahora).

### 6.2 Separación de identidades

| Tipo | Rol | Creación | Acceso |
|------|-----|----------|--------|
| Personal interno | `USUARIO` / `ADMIN` | Solo ADMIN (modo exclusivo) | Panel ERP |
| Cliente marketplace | `CLIENTE` | Autoregistro marketplace | Tienda / cuenta cliente (futuro) |

### 6.3 Anti-escalamiento

- Registro cliente **hardcode** a `CLIENTE` en servidor.  
- Ignorar cualquier `idRol` / `rol` en el body (`@JsonIgnoreProperties` + no mapear).  
- `@PreAuthorize` de módulos ERP sigue exigiendo `ADMIN` (o roles internos explícitos).  
- No reutilizar `USUARIO` para clientes si ese rol implica pantallas internas.

### 6.4 Compatibilidad

- Mismo JWT / `JwtAuthFilter` / BCrypt.  
- Ampliar `roles` con fila `CLIENTE` cuando se autorice.  
- `registration.mode=BOTH` permite exclusivo interno + público cliente en paralelo.

**Fuera de alcance ahora:** catálogo checkout, pedidos cliente, UI marketplace.

---

## 7. Diseño de bootstrap inicial del primer administrador

### 7.1 Requisitos cubiertos

| Requisito | Enfoque |
|-----------|---------|
| Comprobar que no exista admin | `usuarioRepo.countByRol_IdRol(idAdmin) == 0` (API ya existe) |
| Proceso local controlado | **No** HTTP público; CLI Spring (`ApplicationRunner` bajo perfil `bootstrap`) o comando Maven/one-shot |
| BCrypt existente | Reutilizar bean `BCryptPasswordEncoder` de `SecurityConfig` |
| Sin password en claro en BD | Solo hash |
| Validar correo propietario | Validación `@Email` + confirmación interactiva o env var `BOOTSTRAP_ADMIN_EMAIL` |
| Un solo uso | Si ya hay ADMIN → no-op / exit 0 con mensaje |
| No endpoint público | Fuera de `SecurityFilterChain` expuesto; perfil aparte |
| No reejecutable con efecto | Idempotente por conteo de admins |

### 7.2 Entradas sugeridas (no versionar secretos)

- Interactivo en consola local, **o**  
- Env: `BOOTSTRAP_ADMIN_USERNAME`, `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PASSWORD` (solo en memoria al ejecutar).  
- Activación: `--spring.profiles.active=bootstrap` + `ddl-auto=none` + `sql.init.mode=never`.

### 7.3 Pasos lógicos

1. Arranque perfil `bootstrap`.  
2. Resolver rol `ADMIN` por `nombre_rol` (no asumir id mágico sin verificar).  
3. Si `count admins > 0` → log “bootstrap omitido” y terminar.  
4. Validar email/username/password (longitud mínima alineada a registro).  
5. `passwordEncoder.encode` → insertar usuario `activo=true`, `email_verificado=true` (propietario local) **o** `false` + envío SMTP si se exige verificación del propietario.  
6. Log éxito sin imprimir password.  
7. Salir (evitar dejar el perfil bootstrap en el servicio normal).

### 7.4 Reutilización

- `BCryptPasswordEncoder`, `repositoryUsuario`, `repositoryRolUsuario`, validaciones de `serviceUsuario` (extraer método `crearUsuarioBootstrap` privado/package).  
- **No** reutilizar `POST /api/usuarios` ni `POST /api/auth/registro`.

### 7.5 Alternativa descartada como diseño primario

- SQL manual con hash precocinado: válido como emergencia, peor UX/auditoría que el runner.  
- Copiar usuario desde `solarfishdb`: posible pero arrastra PII; no preferido como mecanismo oficial.

**Esta fase no ejecuta el bootstrap.**

---

## 8. Riesgos de seguridad

| Riesgo | Severidad | Detalle |
|--------|-----------|---------|
| Bypass de verificación si falla SMTP | **Alta** | `registrarUsuario` auto-verifica |
| Registro público siempre abierto | Alta (modo ERP privado) | Endpoint + UI `/register` |
| Enlace de verificación localhost | Alta en no-local | Phishing UX / enlace inútil; correo “correcto” no activa cuenta en el host real |
| Admin API acepta cualquier `idRol` existente | Media | Sin política explícita de promoción; mitiga el hecho de exigir ADMIN |
| Creación libre de roles (`POST /api/roles`) | Media | Un ADMIN puede inventar roles; `hasRole('ADMIN')` no los reconoce automáticamente como privilegio de panel |
| Sin reset de password | Media | Recuperación operacional débil |
| Claim JWT `rol` | Baja | Solo UI; autoridad real en BD (bien) |
| Rate limit solo en memoria | Baja/Media | No compartido entre instancias |
| Cuenta SMTP legada / secretos solo en local | Media | Drift de identidad CE vs Solvix; riesgo de fallo silencioso vía fail-open |
| Bootstrap HTTP público | N/A si se sigue el diseño | Debe evitarse expresamente |
| Discrepancia 401/404 consulta OT | Baja para auth | `/error` no en `permitAll` (R5.2); no es el foco de registro |

---

## 9. Archivos y clases que requerirían modificaciones

*(listado de diseño — **no modificados** en R5.3)*

### Backend

| Área | Archivos |
|------|----------|
| Correo | `EmailService.java` (base URL, fail policy, plantillas invitación) |
| Registro | `serviceUsuario.java`, `controllerUsuarioLogin.java` |
| Admin usuarios | `controllerUsuario.java`, `UsuarioAdminWriteDTO.java` (+ posible `InvitacionDTO`) |
| Seguridad | `SecurityConfig.java` (flags registro; opcional `/error`) |
| Config | `application.properties`, `application-prod.properties`, `.env.example` |
| Bootstrap | nuevo `BootstrapAdminRunner` + `application-bootstrap.properties` (o equivalente) |
| Roles futuros | `data.sql` / semilla documentada para `CLIENTE` (cuando se autorice) |
| Tests | tests de `serviceUsuario`, auth, EmailService mock |

### Frontend

| Área | Archivos |
|------|----------|
| Feature flag registro | `app.routes.ts`, `register/*`, enlaces en login/home |
| Verificación | ya alineada a `/verificar-email/:token`; validar URL del correo |
| Admin usuarios | **nueva** pantalla panel (hoy no existe) para invitar/listar |
| Marketplace | fuera de alcance |

### Operación

| Área | Nota |
|------|------|
| SMTP CE | Cuenta/remitente corporativo; App Password; sin secretos en git |
| Local | Mantener `ddl-auto=none`, `sql.init.mode=never` |

---

## 10. Plan de implementación por etapas

### Etapa 0 — Prerrequisitos (autorización)

- Confirmar cuenta SMTP CE y prueba de envío con log.  
- Decidir fail-open solo en perfil `local-dev`.

### Etapa 1 — Correo y verificación (sin marketplace)

1. Usar `app.frontend.base-url` en enlaces.  
2. Eliminar o acotar fail-open.  
3. Logging estructurado de fallos SMTP (sin secretos).  
4. Prueba de verificación end-to-end en local.

### Etapa 2 — Bootstrap primer ADMIN

1. Implementar runner perfil `bootstrap`.  
2. Ejecutar **una vez** en PC1 contra `computer_electronic`.  
3. Verificar login admin.  
4. Confirmar idempotencia (segunda ejecución no crea otro admin).

### Etapa 3 — Modo registro exclusivo

1. Flag `public-registration.enabled=false`.  
2. Bloquear API + ocultar `/register`.  
3. Alta/invitación admin con rol default `USUARIO`.  
4. Política explícita para asignar `ADMIN`.  
5. UI mínima de usuarios en panel (opcional pero recomendada).

### Etapa 4 — Hardening

1. Reset de password (token + correo).  
2. `/error` en `permitAll` (cierre R5.2).  
3. Restringir creación de roles o mapear privilegios.

### Etapa 5 — Marketplace (futuro, autorización aparte)

1. Rol `CLIENTE`.  
2. Endpoint y flag de registro cliente.  
3. UI marketplace.  
4. Pruebas de no-escalamiento.

**No** mezclar Etapa 5 con el go-live del ERP privado.

---

## 11. Pruebas necesarias para validar la solución

### Correo / verificación

- [ ] SMTP configurado: registro/reenvío genera log de éxito y llega correo.  
- [ ] Enlace del correo usa el host de `app.frontend.base-url`.  
- [ ] Verificar token válido → login permitido.  
- [ ] Token expirado → 400 + reenvío funciona.  
- [ ] Con `fail-open=false`, fallo SMTP **no** marca verificado.  
- [ ] Con SMTP vacío en prod-like → no bypass silencioso.

### Bootstrap

- [ ] Sin admins → crea exactamente 1 ADMIN (hash BCrypt).  
- [ ] Con admin existente → no crea otro.  
- [ ] No existe ruta HTTP pública de bootstrap.  
- [ ] Password no aparece en logs ni en git.

### Registro exclusivo

- [ ] `POST /api/auth/registro` rechazado con flag off.  
- [ ] `/register` no accesible o redirige.  
- [ ] ADMIN crea `USUARIO`; login tras verificación/activación.  
- [ ] No-admin no puede crear usuarios ni asignar `ADMIN`.  
- [ ] Body público no puede forzar `idRol`.

### Seguridad regresiva

- [ ] Módulos ERP siguen exigiendo `ADMIN`.  
- [ ] JWT con claim rol manipulado no eleva privilegios.  
- [ ] Rate limits de auth siguen activos.

### Marketplace (cuando se implemente)

- [ ] Registro cliente solo crea `CLIENTE`.  
- [ ] `CLIENTE` no accede a `/api/usuarios` ni módulos admin.  
- [ ] Modo exclusivo interno sigue cerrado.

### Integridad BD

- [ ] Sin cambios de esquema no autorizados.  
- [ ] `solarfishdb` intacta.  
- [ ] Conteos roles/usuarios documentados post-bootstrap.

---

## 12. Criterio de finalización R5.3

Este documento entrega:

1. Arquitectura actual respaldada por código.  
2. Diagnóstico de correo/verificación con causas demostrables y huecos de log explícitos.  
3. Diseño de registro exclusivo, marketplace futuro y bootstrap.  
4. Riesgos, archivos impactados, plan por etapas y batería de pruebas.

**Fin de FASE R5.3 — sin cambios implementados. Esperando autorización explícita para la siguiente etapa de implementación.**
