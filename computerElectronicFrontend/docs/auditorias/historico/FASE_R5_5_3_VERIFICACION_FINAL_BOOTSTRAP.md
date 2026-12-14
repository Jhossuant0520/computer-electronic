# FASE R5.5.3 — Verificación final del Bootstrap del primer administrador

**Fecha:** 2026-11-19  
**Proyecto:** Computer & Electronic  
**Entorno:** PC1 — Desarrollo  
**Tipo:** auditoría estática (+ lectura `information_schema` sin escritura)  
**Código modificado:** **NO**  
**Bootstrap ejecutado:** **NO**  
**Administrador creado:** **NO**

---

## 1. Archivos inspeccionados

| Archivo |
|---------|
| `bootstrap/BootstrapDatasourceGuard.java` |
| `bootstrap/BootstrapAdminRunner.java` |
| `bootstrap/BootstrapAdminService.java` |
| `bootstrap/BootstrapAdminCredentialSource.java` |
| `bootstrap/BootstrapAdminCredentials.java` |
| `bootstrap/BootstrapAdminResult.java` |
| `repository/AccesRepo/repositoryRolUsuario.java` |
| `application-bootstrap.properties` |
| `application.properties` (defaults JDBC históricos) |
| Controllers (`*Controller*.java`) — búsqueda de “bootstrap” |
| Lectura: `information_schema.TABLES` → `ENGINE` de `roles` |

---

## 2. Verificación del `BootstrapDatasourceGuard`

### 2.1 URL JDBC efectiva

**Evidencia:** `resolveJdbcUrl` abre `dataSource.getConnection()`, lee `getMetaData().getURL()` y cierra con `try-with-resources` (líneas 65–76).

No se limita a leer `spring.datasource.url` de properties.

### 2.2 Validación de schema

| Condición | Comportamiento en código |
|-----------|--------------------------|
| Solo `computer_electronic` | `REQUIRED_SCHEMA.equals(normalized)` |
| `solarfishdb` | excepción explícita `FORBIDDEN_SCHEMA` |
| Otro schema | excepción `unexpected_schema` |
| Vacío / no parseable | excepción `schema_unresolvable` |
| Fallo SQL al conectar/metadatos | `SQLException` → `BootstrapDatasourceException` (bloqueo) |

### 2.3 Recursos

`try (Connection connection = …)` garantiza cierre de la conexión de validación.

### 2.4 Excepción no se ignora para continuar

**Runner** (líneas 57–58, 72–74): llama al guard **antes** de `credentialSource.resolve()`; captura `BootstrapDatasourceException` y produce `FAILED` **sin** llamar a `createFirstAdmin`.

**Service** (líneas 66–71): revalida al inicio; ante fallo retorna `FAILED` **antes** de `synchronized` / lock / `save`.

### 2.5 Orden respecto a credenciales y negocio

```
Runner: guard → credenciales → createFirstAdmin
Service: guard → validate → findByNombreRolForUpdate → count/save
```

**Resultado DataSource:** ninguna ruta de código inspeccionada permite crear el ADMIN si el schema efectivo no es `computer_electronic`. El default histórico `solarfishdb` en `application.properties` queda **bloqueado por guarda**, no por confianza en el archivo local.

---

## 3. Transacción y concurrencia

### 3.1 Lock pesimista

**Evidencia** (`repositoryRolUsuario.java`):

```java
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("SELECT r FROM modelRolUsuario r WHERE r.nombreRol = :nombreRol")
Optional<modelRolUsuario> findByNombreRolForUpdate(...);
```

Uso en servicio: `rolRepo.findByNombreRolForUpdate(ROL_ADMIN)` dentro de `doCreateFirstAdmin`, invocado desde `createFirstAdmin` anotado con `@Transactional`.

### 3.2 Misma transacción / duración del bloqueo

- El proxy Spring abre la transacción al entrar en `createFirstAdmin`.  
- El `SELECT … FOR UPDATE` (vía JPA) ocurre en esa transacción.  
- El `save` del usuario ocurre antes de salir del método.  
- El bloqueo de fila se libera al **commit/rollback** al finalizar el método transaccional.

`synchronized` es **adicional** (intra-JVM), no el único control.

### 3.3 Fallos y rollback

- `PessimisticLockingFailureException` → `FAILED`, sin `save`.  
- `DataIntegrityViolationException` / otras `RuntimeException` en el cuerpo → capturadas y convertidas a `FAILED`.

**Observación (no crítica):** al capturar la excepción sin `setRollbackOnly()` ni relanzar, Spring puede **commitear** una transacción vacía/sin cambios. En este flujo la única escritura es el `save` final; si el `save` falla, no queda ADMIN parcial. Riesgo práctico bajo; higiene transaccional mejorable.

### 3.4 Motor / evidencia PC1

Consulta de solo lectura:

| Schema | Tabla | ENGINE |
|--------|-------|--------|
| `computer_electronic` | `roles` | **InnoDB** |
| `solarfishdb` | `roles` | **InnoDB** |

Con InnoDB, `PESSIMISTIC_WRITE` es coherente con bloqueo de fila entre sesiones. La auditoría **no** ejecutó dos procesos reales concurrentes; la exclusión inter-JVM se basa en el comportamiento estándar InnoDB + código JPA.

### 3.5 Limitaciones documentadas

- Depende de InnoDB (verificado en PC1 para `roles`).  
- Política operativa: una ejecución autorizada a la vez.  
- `synchronized` no sustituye el lock de BD entre JVM.

---

## 4. Ciclo de vida de credenciales

| Control | Evidencia |
|---------|-----------|
| `char[]` password | `BootstrapAdminCredentials`, consola `readPassword` |
| `clearPassword()` en `finally` | Runner (79–82) y Service (161–164) — éxito y error |
| ENV → `toCharArray()` | `fromEnvironment` |
| Sin password en logs | Logs usan `reason=…`, `username`, `userId`, `schema`; no el plano ni el hash |
| Sin args CLI de password | Documentado; credenciales por ENV/consola |
| PowerShell `finally` | `application-bootstrap.properties` líneas 26–30 |
| Ownership | Solo `yes` (case-insensitive) |

### Limitaciones reales de Java

1. `passwordEncoder.encode` / `validateBootstrapPassword` crean un `String` temporal (`new String(char[])`). Ese objeto permanece hasta GC; **no** se puede garantizar borrado físico de memoria.  
2. `System.getenv` expone la password como `String` inmutable en el entorno del proceso hasta que el operador limpie la variable.  
3. La limpieza de variables ENV **no** es automática en código; depende del script PowerShell documentado.

---

## 5. Verificación adicional de seguridad

| Control | Resultado | Evidencia |
|---------|-----------|-----------|
| Perfil `bootstrap` aislado | OK | `@Profile("bootstrap")` en Runner, Service, Guard, CredentialSource |
| No arranque normal | OK | Sin perfil → beans ausentes (probado en R5.5/R5.5.2) |
| Sin endpoint HTTP | OK | Cero coincidencias “bootstrap” en `*Controller*.java` |
| `ddl-auto=none` / `sql.init=never` | OK | `application-bootstrap.properties` |
| Rol por nombre | OK | `findByNombreRolForUpdate("ADMIN")`, `countByRol_NombreRol` |
| BCrypt | OK | `passwordEncoder.encode` |
| Idempotencia | OK | skip si `count > 0`; re-check antes de `save` |
| Exit codes | OK | 0 CREATED / 2 SKIPPED / 1 FAILED |

---

## 6. Riesgos residuales

| Riesgo | Severidad | Notas |
|--------|-----------|--------|
| `String` temporal de password (API BCrypt) | BAJO | Inherente a Java/`BCryptPasswordEncoder` |
| Captura de excepciones sin `setRollbackOnly` | BAJO | Sin escritura parcial en el flujo actual |
| Limpieza ENV manual | BAJO/MEDIO operativo | Mitigado por documentación `finally` |
| Concurrencia no ejercida en MySQL real en esta fase | — | InnoDB verificado; prueba e2e multi-proceso pendiente de autorización |
| Registro público / modo exclusivo fuera de alcance | — | Deuda de fases posteriores |

---

## 7. Hallazgos clasificados

| ID | Severidad | Descripción | Estado |
|----|-----------|-------------|--------|
| — | CRÍTICO | Operar sobre `solarfishdb` | **Resuelto** (guard + orden de invocación) |
| — | ALTO | Solo `synchronized` entre JVM | **Mitigado** (PESSIMISTIC_WRITE + InnoDB en `roles`) |
| R-01 | BAJO | Copias `String` de password para encode/validate | Residual aceptable |
| R-02 | BAJO | Commit de TX vacía si se traga excepción post-fallo de `save` | Residual; sin creación parcial |
| R-03 | BAJO | ENV cleanup no automatizado en proceso Java | Residual operativo |

No se identificaron hallazgos **CRÍTICOS** ni **ALTOS** abiertos tras R5.5.2.

---

## 8. Veredicto final

### **APROBADO CON OBSERVACIONES**

Los controles críticos de R5.5.1 (destino de BD, aislamiento, BCrypt, rol por nombre, ausencia de HTTP) están correctamente implementados y verificados estáticamente. Las observaciones residuales no impiden una futura ejecución controlada, pero deben respetarse (una sola JVM, checklist de ENV, schema InnoDB ya confirmado en PC1).

**Este veredicto no autoriza ejecutar el bootstrap ni crear el primer administrador.**

---

## Cierre

Auditoría R5.5.3 completada sin ejecución del perfil `bootstrap`, sin escrituras y sin cambios de código.

**DETENERSE — esperar autorización explícita para cualquier ejecución real.**
