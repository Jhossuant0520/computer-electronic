# FASE R5.5 — Bootstrap del primer administrador

**Fecha:** 2026-11-19  
**Proyecto:** Computer & Electronic  
**PC:** PC1 — Desarrollo  
**Estado:** mecanismo implementado y probado en aislamiento · **bootstrap NO ejecutado** · **sin escrituras en BD reales**

---

## 1. Auditoría previa

| Elemento | Hallazgo |
|----------|----------|
| `modelUsuario` | Campos: `username` (UNIQUE), `password_hash`, `email` (UNIQUE), `activo`, `email_verificado`, tokens, `id_rol` FK NOT NULL |
| `modelRolUsuario` | `nombre_rol` UNIQUE; relación `@ManyToOne` EAGER desde usuario |
| Repos | `findByNombreUsuario`, `findByEmail`, `countByRol_IdRol`; se añadió `countByRol_NombreRol` |
| `serviceUsuario` | Registro público fuerza rol id=2; alta admin exige JWT; BCrypt vía bean compartido |
| Seguridad | Sin endpoint de bootstrap previo; auth JWT + `@PreAuthorize("hasRole('ADMIN')")` |
| Validación registro | username 3–50, email, password min 8 |
| BCrypt | `SecurityConfig.passwordEncoder()` → `BCryptPasswordEncoder` |
| Local props | `spring.config.import=optional:file:./application-local.properties` (raíz del módulo) |
| Roles | Resolver **`ADMIN` por nombre**, no por id numérico |

No se modificó el esquema ni las entidades JPA (solo método de conteo en repositorio).

---

## 2. Archivos creados y modificados

### Creados

| Archivo |
|---------|
| `bootstrap/BootstrapAdminRunner.java` |
| `bootstrap/BootstrapAdminService.java` |
| `bootstrap/BootstrapAdminCredentialSource.java` |
| `bootstrap/BootstrapAdminCredentials.java` |
| `bootstrap/BootstrapAdminResult.java` |
| `application-bootstrap.properties` |
| Tests: `BootstrapAdminServiceTest`, `BootstrapAdminProfileIsolationTest`, `BootstrapAdminCredentialSourceTest`, `BootstrapAdminNoPasswordInLogsTest` |
| Este informe |

### Modificados

| Archivo | Cambio |
|---------|--------|
| `repositoryUsuario.java` | `countByRol_NombreRol(String)` |
| `application-local.properties.example` | Nota de variables bootstrap (sin secretos) |

**No modificados:** `application-prod.properties` (seguridad intacta), entidades solares, marketplace, `solarfishdb`, Cloudflare/PC2.

---

## 3. Diseño del mecanismo

```
Perfil "bootstrap" únicamente
        │
        ▼
BootstrapAdminRunner (ApplicationRunner, sin HTTP)
        │
        ├─ CredentialSource: ENV (preferido Windows) → fallback Console
        │
        └─ BootstrapAdminService
              ├─ validar username/email/password + ownership del correo
              ├─ findByNombreRol("ADMIN")
              ├─ countByRol_NombreRol("ADMIN") → skip si > 0
              ├─ conflictos username/email → fail sin escritura
              ├─ BCrypt + email_verificado=true (confirmación local explícita)
              └─ synchronized + re-check anti-concurrencia JVM
```

### Propiedades del perfil (`application-bootstrap.properties`)

- `spring.jpa.hibernate.ddl-auto=none`
- `spring.sql.init.mode=never`
- `spring.jpa.defer-datasource-initialization=false`
- `spring.main.web-application-type=none` (sin Tomcat)
- `app.bootstrap.exit-process=true` (en tests se evita matar la JVM)

### Credenciales (Windows)

**Preferido:** variables de entorno temporales (fiables en PowerShell/IDE; la consola interactiva `System.console()` suele ser `null` en IDE).

| Variable | Uso |
|----------|-----|
| `BOOTSTRAP_ADMIN_USERNAME` | Username 3–50 |
| `BOOTSTRAP_ADMIN_EMAIL` | Correo del propietario |
| `BOOTSTRAP_ADMIN_PASSWORD` | Mín. 8 caracteres (nunca en args CLI ni git) |
| `BOOTSTRAP_ADMIN_EMAIL_OWNED` | `yes` — confirma control del correo y autorización a marcar verificado |

Fallback: consola interactiva si hay `System.console()`.

### Verificación de correo

El primer ADMIN queda `email_verificado=true` **solo** tras confirmación local explícita (`EMAIL_OWNED`). No hay bypass general del flujo SMTP de registro público (R5.4 fail-closed intacto).

---

## 4. Justificación de seguridad

| Riesgo | Mitigación |
|--------|------------|
| Endpoint público de init | No existe; beans solo con `@Profile("bootstrap")` |
| Arranque accidental | Perfil explícito; no activo en `test`/default/prod |
| Doble admin | Idempotencia por conteo + `synchronized` |
| Password en logs/git/args | Solo env/consola; logs sin plano ni hash completo |
| SMTP caído bloquea recuperación | Bootstrap verificado localmente con ownership |
| Escalación vía registro | No usa `/api/auth/registro` ni `/api/usuarios` |
| DDL / data.sql | Forzado `none` / `never` en perfil bootstrap |

---

## 5. Comando documentado para Windows (NO ejecutado en R5.5)

PowerShell (sesión temporal; no versionar secretos):

```powershell
cd "C:\Users\Jhossuan C\Documents\Computer&Electronic\computerElectronicBackend"

$env:BOOTSTRAP_ADMIN_USERNAME = "tu_usuario_admin"
$env:BOOTSTRAP_ADMIN_EMAIL = "tu_correo_corporativo@dominio"
$env:BOOTSTRAP_ADMIN_PASSWORD = "********"
$env:BOOTSTRAP_ADMIN_EMAIL_OWNED = "yes"

# application-local.properties debe apuntar a computer_electronic
# con ddl-auto=none y sql.init.mode=never

mvn -q spring-boot:run "-Dspring-boot.run.profiles=bootstrap"

# Limpiar secretos de la sesión:
Remove-Item Env:BOOTSTRAP_ADMIN_PASSWORD, Env:BOOTSTRAP_ADMIN_USERNAME, Env:BOOTSTRAP_ADMIN_EMAIL, Env:BOOTSTRAP_ADMIN_EMAIL_OWNED -ErrorAction SilentlyContinue
```

**Confirmación R5.5:** este comando **no** se ejecutó. No se creó el usuario real.

---

## 6. Resultados de las pruebas

```text
mvn -q "-Dtest=BootstrapAdminServiceTest,BootstrapAdminProfileIsolationTest,BootstrapAdminCredentialSourceTest,BootstrapAdminNoPasswordInLogsTest" test
→ exit code 0
```

| # | Caso | Resultado |
|---|------|-----------|
| 1 | Sin admins → crea uno | OK |
| 2 | Con admin → skip | OK |
| 3 | Sin rol ADMIN → fail | OK |
| 4 | Sin credenciales / password corto → no inserta | OK |
| 5 | Username duplicado → no modifica | OK |
| 6 | Correo duplicado → no modifica | OK |
| 7 | Password solo BCrypt | OK |
| 8 | Perfil bootstrap ausente en arranque `test` | OK |
| 9 | Sin endpoint HTTP bootstrap | OK |
| 10 | Password/hash completo no en logs | OK |

Base usada en tests: mocks / H2 de perfil `test`. **No** se usó `computer_electronic` para escrituras.

---

## 7. Confirmaciones finales

| Afirmación | Estado |
|------------|--------|
| Bootstrap **NO** ejecutado contra MySQL real | Confirmado |
| Sin INSERT/UPDATE/DELETE/DDL manual en `computer_electronic` | Confirmado |
| `solarfishdb` intacta | Confirmado |
| Sin marketplace / invitaciones / multiempresa / nuevos roles | Confirmado |
| `ddl-auto=none` en perfil bootstrap | Confirmado |
| Listo para ejecución manual **autorizada** posterior | Sí |

---

## 8. Criterio de finalización

Mecanismo implementado, aislado al perfil `bootstrap`, probado sin tocar bases reales y documentado.

**Fin de FASE R5.5 — DETENERSE. No ejecutar el bootstrap ni continuar a R5.6 sin autorización.**
