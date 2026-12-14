# FASE R5.5.7.1 — Corrección SecurityConfig / perfil Bootstrap

**Fecha:** 2026-11-22  
**Proyecto:** Computer & Electronic  
**Entorno:** PC1 — Desarrollo  
**Fase anterior:** R5.5.7 (intento de bootstrap interrumpido por fallo de contexto)  
**Bootstrap real ejecutado:** **NO**  
**Escrituras en `computer_electronic`:** **NINGUNA**

---

## 1. Causa raíz

El perfil `bootstrap` define:

```properties
spring.main.web-application-type=none
```

En modo no-web, Spring Boot **no** registra la infraestructura Servlet de Security (`HttpSecurity`).

`SecurityConfig` (siempre activa) declaraba:

- `SecurityFilterChain securityFilterChain(HttpSecurity http)` → exige el bean `HttpSecurity`
- Además, el constructor inyectaba `JwtAuthFilter` y el mismo `@Configuration` alojaba `BCryptPasswordEncoder`

Resultado al arrancar bootstrap:

```text
UnsatisfiedDependencyException:
No qualifying bean of type HttpSecurity available
```

El backend web normal no se veía afectado; solo el arranque no-web del bootstrap.

---

## 2. Corrección aplicada

| Cambio | Detalle |
|--------|---------|
| **Nuevo** `PasswordEncoderConfig` | Bean `BCryptPasswordEncoder` compartido (web y no-web) |
| `SecurityConfig` | Anotada con `@ConditionalOnWebApplication(type = SERVLET)` |
| `SecurityConfig` | Eliminado el `@Bean passwordEncoder()` (movido) |
| Resto de `SecurityConfig` | Sin cambios de reglas HTTP, CORS, JWT filter, 401/403 |

No se excluyó Spring Security de forma global. No se tocó `application-prod.properties`, JDBC ni `BootstrapDatasourceGuard`.

---

## 3. Archivos modificados / creados

| Archivo | Acción |
|---------|--------|
| `security/PasswordEncoderConfig.java` | **Nuevo** |
| `security/SecurityConfig.java` | Condicional Servlet + sin PasswordEncoder |
| `bootstrap/BootstrapSecurityContextTest.java` | **Nuevo** — contexto bootstrap/no-web |
| `bootstrap/BootstrapAdminProfileIsolationTest.java` | Assert `SecurityFilterChain` + encoder en perfil normal |
| Este informe | — |

---

## 4. Pruebas ejecutadas

### Suite principal

```text
mvn -q -Dtest="BootstrapSecurityContextTest,BootstrapAdminProfileIsolationTest,BootstrapAdminServiceTest,BootstrapDatasourceGuardTest,BootstrapAdminRunnerExceptionMappingTest,BootstrapAdminCredentialSourceTest,BootstrapAdminNoPasswordInLogsTest,BootstrapAdminTransactionalRollbackTest,JwtAuthFilterTest,AuthRateLimiterTest,ClientIpResolverTest" test
```

**Resultado:** exit code `0`.

### Regresión seguridad controladores

```text
mvn -q -Dtest="ControllerUsuarioSecurityTest,ControllerRolUsuarioSecurityTest,CuentaSecurityContextTest" test
```

**Resultado:** exit code `0`.

| Verificación | Resultado |
|--------------|-----------|
| Contexto `bootstrap` + `web-application-type=none` arranca | OK |
| Sin `SecurityFilterChain` / sin `SecurityConfig` en no-web | OK |
| `BCryptPasswordEncoder` disponible en bootstrap | OK |
| `BootstrapAdminService` construible | OK |
| Perfil `test`/normal crea `SecurityFilterChain` | OK |
| `JwtAuthFilterTest` / `AuthRateLimiterTest` / `ClientIpResolverTest` | OK |
| Pruebas unitarias/IT bootstrap existentes | OK |

---

## 5. Confirmaciones de seguridad operativa

| Acción | Estado |
|--------|--------|
| Bootstrap real (creación ADMIN) | **No ejecutado** |
| INSERT usuarios | **No** |
| Cambios en `computer_electronic` / `solarfishdb` | **No** |
| PC2 / Cloudflare / prod | **No** |
| Respaldo `computer_electronic_20261120_205257.sql` | **Conservado** (no eliminado) |

---

## 6. Riesgos residuales

| Riesgo | Severidad | Notas |
|--------|-----------|--------|
| `JwtAuthFilter` sigue siendo `@Component` en no-web | BAJO | Bean inerte; no construye `HttpSecurity` |
| `RestTemplate`/`ObjectMapper` solo en `SecurityConfig` (web) | BAJO | No había otros consumidores en `main` |
| Reintento de bootstrap | — | Pendiente de autorización tras esta corrección |

---

## 7. Veredicto

### **CORREGIDO — listo para reintentar R5.5.7 bajo autorización explícita**

La incompatibilidad `HttpSecurity` / `web-application-type=none` está resuelta. La seguridad HTTP del perfil normal permanece intacta.

**No ejecutar el Bootstrap en esta fase.** Esperar nuevas instrucciones para retomar R5.5.7 con consola interactiva.

---

## Cierre

Fase R5.5.7.1 completada. Detenerse.
