# FASE R5.5.1 — Auditoría estática de seguridad del Bootstrap del primer administrador

**Fecha:** 2026-11-19  
**Proyecto:** Computer & Electronic  
**Entorno:** PC1 — Desarrollo  
**Tipo:** auditoría estática (solo lectura)  
**Bootstrap ejecutado:** **NO**  
**Cambios de código/configuración:** **NINGUNO**  
**Escrituras en BD:** **NINGUNA**

---

## 1. Resumen ejecutivo

El mecanismo de bootstrap está **bien aislado por perfil** (`@Profile("bootstrap")`), **sin endpoint HTTP**, usa **BCrypt**, resuelve el rol **`ADMIN` por nombre**, es **idempotente en una sola JVM** y las pruebas unitarias/de aislamiento cubren la lógica principal.

Existe un defecto de configuración **crítico latente**: con `mvn spring-boot:run -Dspring-boot.run.profiles=bootstrap`, la URL JDBC **no** está fijada en `application-bootstrap.properties`. Depende de `application-local.properties` (import opcional). Si ese archivo falta, el CWD es incorrecto o no redefine la URL, Spring cae al default de `application.properties`: **`jdbc:mysql://localhost:3306/solarfishdb`**. El código **no** valida ni rechaza esa base.

### Conclusión

**NO APROBADO**

Deben corregirse (en una fase autorizada posterior) al menos el **fail-fast de base de datos objetivo** antes de considerar una ejecución real. Esta conclusión **no** autoriza el bootstrap ni implica que el diseño general sea inválido: el aislamiento y la lógica de creación son sólidos, pero el riesgo de apuntar a `solarfishdb` es inaceptable sin guarda automática.

---

## 2. Archivos inspeccionados

| Archivo | Rol |
|---------|-----|
| `bootstrap/BootstrapAdminRunner.java` | Arranque del proceso |
| `bootstrap/BootstrapAdminService.java` | Creación / validación / idempotencia |
| `bootstrap/BootstrapAdminCredentialSource.java` | ENV + consola |
| `bootstrap/BootstrapAdminCredentials.java` | DTO en memoria + clear password |
| `bootstrap/BootstrapAdminResult.java` | Resultado tipado |
| `application-bootstrap.properties` | Perfil aislado |
| `application.properties` | Defaults JDBC / ddl / import local |
| `application-local.properties` (gitignored, lectura) | Override PC1 actual |
| `application-prod.properties` | Sin cambios de bootstrap |
| `repositoryUsuario.java` | `countByRol_NombreRol` |
| Tests bootstrap (`*BootstrapAdmin*Test.java`) | Cobertura |
| `pom.xml` | Sin Flyway/Liquibase |
| `FASE_R5_5_BOOTSTRAP_PRIMER_ADMIN.md` | Comando documentado |

---

## 3. Arquitectura real del mecanismo

```
mvn spring-boot:run -Dspring-boot.run.profiles=bootstrap
        │
        ▼
Spring carga application.properties
  └─ spring.config.import → ./application-local.properties (si existe)
  └─ application-bootstrap.properties (perfil)
        │
        ▼
web-application-type=none  → sin Tomcat / sin HTTP
        │
        ▼
Beans @Profile("bootstrap"):
  CredentialSource → Service → Runner (ApplicationRunner)
        │
        ▼
Validación → findByNombreRol("ADMIN") → count admins
        │
        ├─ ya hay ADMIN → SKIP
        └─ crea 1 usuario (BCrypt, activo, email_verificado)
        │
        ▼
SpringApplication.exit + System.exit (si app.bootstrap.exit-process=true)
```

No hay mapeo `@RequestMapping` / controlador con “bootstrap”. Los únicos usos de “bootstrap” en `src/main/java` están bajo el paquete `bootstrap`.

---

## 4. Auditoría del aislamiento del perfil

| Comprobación | Resultado |
|--------------|-----------|
| `BootstrapAdminRunner` `@Profile("bootstrap")` | OK |
| `BootstrapAdminService` `@Profile("bootstrap")` | OK |
| `BootstrapAdminCredentialSource` `@Profile("bootstrap")` | OK |
| Records `Credentials` / `Result` (no beans) | N/A — correcto |
| Activación en `default` / `test` / `prod` sin perfil | No — beans no se cargan |
| Endpoint HTTP | No existe |
| Test aislamiento perfil `test` | Beans ausentes (probado en R5.5) |

`application-bootstrap.properties` fija `web-application-type=none`, `ddl-auto=none`, `sql.init.mode=never` — coherente con un proceso one-shot, no con un servidor expuesto.

**No se halló activación accidental por nombre de perfil `local`:** el override PC1 es un **archivo importado**, no el perfil Spring `local`.

---

## 5. Auditoría de conexión a base de datos

### 5.1 Resolución efectiva de propiedades

Al ejecutar desde el directorio del módulo backend:

`mvn spring-boot:run "-Dspring-boot.run.profiles=bootstrap"`

1. Se activa el perfil `bootstrap`.  
2. Se carga `application.properties` (classpath).  
3. Se importa `optional:file:./application-local.properties` (CWD = raíz del módulo).  
4. Se aplica `application-bootstrap.properties` (perfil).

| Propiedad | `application.properties` | `application-local` (PC1 hoy) | `application-bootstrap` | Efecto esperado en PC1 *con* local OK |
|-----------|--------------------------|-------------------------------|-------------------------|----------------------------------------|
| `spring.datasource.url` | default **`…/solarfishdb`** | **`…/computer_electronic`** | *(no define)* | `computer_electronic` |
| `ddl-auto` | `update` | `none` | **`none`** | `none` |
| `sql.init.mode` | `always` | `never` | **`never`** | `never` |
| Flyway/Liquibase | no hay dependencia | — | — | no migraciones auto |

### 5.2 Hallazgo crítico — sin guarda de base objetivo

El perfil bootstrap **no** declara `spring.datasource.url` ni valida el nombre del schema. La seguridad operativa depende de:

- existencia de `application-local.properties` en el CWD correcto;
- que ese archivo mantenga la URL de `computer_electronic`.

Si el import falla (archivo ausente, CWD distinto al módulo, URL borrada), el fallback es **`solarfishdb`**.

Estado actual PC1 (lectura): local apunta a `computer_electronic` y reitera `ddl-auto=none` / `sql.init.mode=never`. Eso **mitiga** el riesgo hoy, pero **no lo elimina** en código.

### 5.3 DDL / init

Con perfil `bootstrap` activo, `application-bootstrap.properties` impone `ddl-auto=none` y `sql.init.mode=never`, anulando los defaults peligrosos de `application.properties` para esas claves. No hay Flyway en el `pom.xml`.

---

## 6. Auditoría de credenciales

| Aspecto | Evaluación |
|---------|------------|
| Origen preferente ENV | OK — adecuado en Windows/IDE |
| Fallback consola | OK — si `System.console()` existe; en IDE suele ser null |
| Username 3–50 | OK — alineado a registro |
| Email regex | OK — formato básico |
| Password min 8 | OK — alineado a `RegistroRequestDTO`; sin complejidad extra |
| `EMAIL_OWNED` | OK — sin confirmación no crea |
| Credenciales parciales en ENV | Devuelve `Optional` presente → `validate` falla → **no inserta** |
| Password mismatch en consola | Password null + owned false → **no inserta** |
| Logs sin password / sin hash completo | OK en servicio; test de logs en R5.5 |
| Secretos en git | No en sources versionados; local gitignored |
| Limpieza ENV post-ejecución | **Solo documentada** (PowerShell `Remove-Item`); **no automática en código** |

**Escenario “credencial incompleta crea usuario”:** no se observó. `validate()` bloquea username/email/password/ownership insuficientes antes de `save`.

---

## 7. Auditoría de autorización y creación de ADMIN

| Regla | Evidencia | Estado |
|-------|-----------|--------|
| Rol por nombre `ADMIN` | `rolRepo.findByNombreRol(ROL_ADMIN)` | OK |
| Conteo por nombre | `countByRol_NombreRol("ADMIN")` | OK |
| Sin rol ADMIN → aborta | return FAILED | OK |
| Ya hay ADMIN → skip | SKIPPED, sin `save` | OK |
| Conflicto username/email | FAILED, sin modificar | OK |
| Solo BCrypt | `passwordEncoder.encode` | OK |
| `activo=true` / `email_verificado=true` | Solo tras ownership confirmado | OK (diseño) |
| Rol no viene de ENV | Hardcode `adminRol` resuelto | OK |
| No actualiza admins existentes | Solo `save` de entidad nueva | OK |

No hay vía para asignar `USUARIO` u otro rol vía variables de entorno.

---

## 8. Auditoría de transacciones y concurrencia

| Tema | Análisis |
|------|----------|
| `@Transactional` en `createFirstAdmin` | Presente; rollback ante excepción no capturada |
| Captura de `DataIntegrityViolationException` | Evita filtrar detalles; trata carrera de UNIQUE |
| `synchronized (lock)` | Solo **intra-JVM** |
| Re-check de conteo antes de `save` | Reduce ventana en un proceso |
| Dos procesos Maven/JVM en paralelo | **Pueden** crear dos ADMIN distintos (usernames distintos) — `synchronized` no aplica entre procesos |
| Idempotencia | Fuerte si hay ≥1 ADMIN o mismo username/email; débil ante doble proceso con credenciales distintas |

---

## 9. Auditoría de terminación del proceso

| Aspecto | Evaluación |
|---------|------------|
| `app.bootstrap.exit-process=true` en bootstrap | OK — salida real |
| `SpringApplication.exit` + `System.exit` | Cierra contexto (pool Hikari) y termina JVM |
| Fallo de validación | exit code 1 |
| Éxito / skip | exit code 0 (`isSuccess()` incluye SKIPPED) |
| Tests | Diseñados para no activar el runner con `System.exit` (perfil test sin beans) |
| Efecto Maven | `System.exit` es brusco pero coherente con one-shot; documentado |

La terminación es **necesaria** para no dejar un proceso Spring vivo sin web. Implementación aceptable para el perfil aislado.

---

## 10. Evaluación de las pruebas automatizadas

| Suite | Cubierto de verdad | Solo supuesto / no cubierto |
|-------|--------------------|-----------------------------|
| `BootstrapAdminServiceTest` | Crear, skip, sin rol, sin creds, duplicados, BCrypt, rol por nombre, ownership | Concurrencia multi-JVM; BD real |
| `BootstrapAdminProfileIsolationTest` | Beans ausentes en `test`; rutas inventadas → 401; controllers sin “bootstrap” | Arranque real con perfil `bootstrap` + MySQL |
| `BootstrapAdminCredentialSourceTest` | Parsing ownership | Lectura real de ENV / consola |
| `BootstrapAdminNoPasswordInLogsTest` | Password y `$2a$` no en mensajes del servicio | Logs del `Runner` / Maven |

**No re-ejecutadas** en R5.5.1 (restricción: evitar cualquier camino hacia BD reales). La evaluación se basa en inspección estática del código de test y resultados ya reportados en R5.5.

---

## 11. Vulnerabilidades o defectos encontrados

### H-01 — CRÍTICO

- **Archivo:** `application.properties`, `application-bootstrap.properties`, ausencia de guarda en `BootstrapAdminRunner` / `BootstrapAdminService`  
- **Propiedad:** `spring.datasource.url`  
- **Evidencia:** default `jdbc:mysql://localhost:3306/solarfishdb`; bootstrap no fija ni valida el schema; import local es opcional y depende del CWD.  
- **Riesgo:** ejecución autorizada mal preparada podría crear el primer ADMIN en **`solarfishdb`** o en otra BD.  
- **Recomendación:** fail-fast si la URL no contiene `/computer_electronic` (o propiedad `app.bootstrap.required-datasource-url`); opcionalmente fijar URL solo vía local/env explícitos sin default histórico en el camino bootstrap.

### H-02 — ALTO

- **Archivo/clase:** `BootstrapAdminService` (`synchronized`)  
- **Método:** `createFirstAdmin` / `doCreateFirstAdmin`  
- **Evidencia:** exclusión solo en el mismo JVM; dos procesos concurrentes con usernames distintos pueden crear dos ADMIN.  
- **Riesgo:** duplicidad de administradores.  
- **Recomendación:** documentar “una sola ejecución”; o candado DB (`SELECT … FOR UPDATE` / tabla advisory / constraint de “único ADMIN” a nivel de negocio).

### H-03 — MEDIO

- **Archivo:** `BootstrapAdminCredentialSource` / docs R5.5  
- **Evidencia:** limpieza de `BOOTSTRAP_ADMIN_*` solo en instrucciones PowerShell, no en el runner.  
- **Riesgo:** password permanece en el entorno de la sesión.  
- **Recomendación:** checklist obligatorio post-ejecución; o wrapper script que limpie siempre.

### H-04 — MEDIO

- **Archivo/clase:** `BootstrapAdminService.validate`  
- **Evidencia:** solo longitud ≥ 8; sin complejidad adicional.  
- **Riesgo:** password débil aceptada (igual que registro público).  
- **Recomendación:** política explícita para bootstrap (mayúscula/dígito/símbolo) si se exige antes de prod.

### H-05 — BAJO

- **Archivo/clase:** `BootstrapAdminCredentialSource.isOwnedConfirmed`  
- **Evidencia:** acepta `yes`/`y`/`true`/`si` vía ENV sin segundo factor.  
- **Riesgo:** quien controla la sesión puede auto-confirmar ownership.  
- **Recomendación:** aceptable en PC1 local; no usar el mismo modelo en entornos compartidos.

### H-06 — BAJO

- **Archivo/clase:** `BootstrapAdminResult.isSuccess`  
- **Evidencia:** `SKIPPED_ALREADY_EXISTS` retorna exit code 0.  
- **Riesgo:** scripts CI podrían interpretar “éxito” cuando no se creó nada (semántica discutible, no insegura).  
- **Recomendación:** exit code distinto para SKIP si se automatiza.

---

## 12. Riesgos pendientes

1. Dependencia operativa de `application-local.properties` + CWD correcto.  
2. Concurrencia multi-proceso.  
3. Password de sesión ENV no auto-limpiada.  
4. Primer ADMIN con `email_verificado=true` sin prueba SMTP (diseño consciente; ownership débil).  
5. Registro público sigue existiendo en la app normal (fuera del bootstrap; deuda R5.3/exclusivo).

---

## 13. Recomendaciones de corrección (NO aplicadas)

1. **Obligatoria antes de ejecutar:** fail-fast de datasource → solo `computer_electronic`.  
2. Loguear (sin secretos) el JDBC URL efectivo / schema al inicio del runner.  
3. Checklist pre-flight: verificar local URL, roles ADMIN/USUARIO, usuarios=0.  
4. Documentar/enforce single-flight (un solo proceso).  
5. Script wrapper PowerShell que limpie ENV en `finally`.  
6. (Opcional) endurecer política de password del bootstrap.

---

## 14. Matriz de resultados

| Área | Resultado | Severidad máx. |
|------|-----------|----------------|
| Aislamiento perfil | Cumple | — |
| Sin HTTP | Cumple | — |
| ddl-auto / sql.init en perfil bootstrap | Cumple | — |
| Conexión BD / anti-solarfishdb | **No cumple (sin guarda)** | **CRÍTICO** |
| Credenciales / no crear con datos inválidos | Cumple | MEDIO (ENV cleanup) |
| Rol ADMIN por nombre / BCrypt / idempotencia 1 JVM | Cumple | ALTO (multi-JVM) |
| Terminación proceso | Cumple | BAJO |
| Pruebas | Parcialmente suficientes | — |

---

## Conclusión formal

**NO APROBADO**

Motivo principal: **H-01** — posibilidad real de apuntar a `solarfishdb` (u otra BD) si falla el override local, sin rechazo automático en el mecanismo de bootstrap.

Tras corregir H-01 (y valorar H-02), una nueva auditoría rápida o checklist firmado podría reconsiderar el veredicto hacia *APROBADO* / *APROBADO CON OBSERVACIONES*.

**Esta fase no autoriza ejecutar el bootstrap, crear el administrador, ni aplicar correcciones.**

**DETENERSE — esperar autorización expresa.**
