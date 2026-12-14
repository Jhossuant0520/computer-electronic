# FASE R5.5.2 — Corrección de seguridad del Bootstrap del primer administrador

**Fecha:** 2026-11-19  
**Proyecto:** Computer & Electronic  
**Entorno:** PC1 — Desarrollo  
**Fase anterior:** R5.5.1 (NO APROBADO)  
**Bootstrap ejecutado:** **NO**  
**Escrituras en MySQL real:** **NINGUNA**

---

## 1. Hallazgos corregidos

| ID | Severidad | Estado |
|----|-----------|--------|
| H-01 | CRÍTICO | **Corregido** — fail-fast DataSource solo `computer_electronic` |
| H-02 | ALTO | **Mitigado** — lock pesimista de fila `roles.ADMIN` + política de ejecución única |
| H-03 | MEDIO | **Mejorado** — clear en `finally` + documentación PowerShell `finally` |
| H-04 | MEDIO | **Corregido** — política bootstrap (mayúscula/minúscula/dígito/especial) |
| H-05 | BAJO | **Ajustado** — ownership exige exactamente `yes` |
| H-06 | BAJO | **Corregido** — exit codes 0 / 2 / 1 |

---

## 2. Archivos modificados / creados

| Archivo | Cambio |
|---------|--------|
| `bootstrap/BootstrapDatasourceGuard.java` | **Nuevo** — validación URL JDBC efectiva |
| `bootstrap/BootstrapAdminService.java` | Guard + lock for-update + password policy |
| `bootstrap/BootstrapAdminRunner.java` | Guard **antes** de credenciales; exit codes; clear password |
| `bootstrap/BootstrapAdminResult.java` | `exitCode()` 0/2/1 |
| `bootstrap/BootstrapAdminCredentialSource.java` | Ownership solo `yes` |
| `repository/AccesRepo/repositoryRolUsuario.java` | `findByNombreRolForUpdate` (PESSIMISTIC_WRITE) |
| `application-bootstrap.properties` | Docs fail-fast, finally PowerShell, exit codes |
| Tests: `BootstrapDatasourceGuardTest`, actualización de suites bootstrap | Cobertura H-01…H-06 |
| Este informe | — |

**No modificados:** `application-prod.properties`, entidades solares, datos MySQL, marketplace.

---

## 3. Diseño de la protección de datasource (H-01)

`BootstrapDatasourceGuard`:

1. Obtiene conexión del `DataSource` de Spring.  
2. Lee `DatabaseMetaData.getURL()` (URL **efectiva**, no solo properties).  
3. Extrae el schema (path tras host, antes de `?`).  
4. Permite **solo** `computer_electronic`.  
5. Rechaza `solarfishdb` y cualquier otro nombre / vacío / no parseable.  
6. Lanza `BootstrapDatasourceException` (bloqueo real).

Invocación:

- **Runner:** `assertComputerElectronicOnly()` **antes** de resolver credenciales.  
- **Service:** vuelve a validar al inicio de `createFirstAdmin()` (defensa en profundidad).

No depende de que exista `application-local.properties`: si el DataSource apunta mal, falla igual.

Logs: solo el **nombre de schema**, nunca usuario/password ni query string completa con secretos.

---

## 4. Evidencia de bloqueo de `solarfishdb`

Pruebas (`BootstrapDatasourceGuardTest`):

| Caso | Resultado |
|------|-----------|
| URL `…/computer_electronic` | Continúa |
| URL `…/solarfishdb` | `BootstrapDatasourceException` con mensaje de bloqueo |
| URL `…/otra_db` | Bloqueo |
| URL vacía / inválida | Bloqueo |
| Service con guard en fallo | `FAILED` **sin** llamar a `findByNombreRolForUpdate` / `save` |

---

## 5. Protección de concurrencia y limitaciones (H-02)

| Capa | Mecanismo |
|------|-----------|
| Intra-JVM | `synchronized` en `createFirstAdmin` |
| Inter-proceso / transacciones | `findByNombreRolForUpdate("ADMIN")` → `PESSIMISTIC_WRITE` sobre fila existente en `roles` |
| Sin schema nuevo | No tablas, no migraciones, no dependencias nuevas |

**Limitaciones explícitas:**

- El lock pesimista depende del motor (InnoDB en MySQL/MariaDB de PC1).  
- No se afirma que `synchronized` proteja varias JVM por sí solo.  
- **Política operativa:** una sola ejecución autorizada del perfil `bootstrap` a la vez.  
- Si el lock no se obtiene → `FAILED` con mensaje de reintento (probado).

---

## 6. Gestión de credenciales (H-03)

- `char[]` + `clearPassword()` en `finally` del Runner y del Service.  
- Sin secretos en git.  
- Sin password/hash completo en logs (regresión de test).  
- Java no garantiza borrado físico de memoria: se limpia el buffer controlado; no se promete más.  
- Documentado en `application-bootstrap.properties` el patrón PowerShell:

```powershell
try {
  # definir BOOTSTRAP_ADMIN_* y ejecutar mvn con perfil bootstrap
} finally {
  Remove-Item Env:BOOTSTRAP_ADMIN_PASSWORD, Env:BOOTSTRAP_ADMIN_USERNAME,
    Env:BOOTSTRAP_ADMIN_EMAIL, Env:BOOTSTRAP_ADMIN_EMAIL_OWNED -ErrorAction SilentlyContinue
}
```

---

## 7. Política de contraseña (H-04)

Solo bootstrap (`validateBootstrapPassword`):

- Mínimo 8 caracteres  
- ≥1 mayúscula  
- ≥1 minúscula  
- ≥1 dígito  
- ≥1 carácter especial  

**No** modifica el registro público ni usuarios existentes.

Ownership (H-05): `BOOTSTRAP_ADMIN_EMAIL_OWNED` debe ser exactamente `yes` (case-insensitive).

Exit codes (H-06):

| Resultado | Código |
|-----------|--------|
| CREATED | 0 |
| SKIPPED_ALREADY_EXISTS | 2 |
| FAILED | 1 |

---

## 8. Pruebas ejecutadas y resultados

```text
mvn -q "-Dtest=BootstrapAdminServiceTest,BootstrapAdminProfileIsolationTest,BootstrapAdminCredentialSourceTest,BootstrapAdminNoPasswordInLogsTest,BootstrapDatasourceGuardTest" test
→ exit code 0
```

| Suite | Resultado |
|-------|-----------|
| `BootstrapDatasourceGuardTest` | OK (bloqueo solarfishdb / otras / vacías) |
| `BootstrapAdminServiceTest` | OK (12 tests incl. concurrencia 1 JVM, lock, guard) |
| `BootstrapAdminCredentialSourceTest` | OK (yes, password policy, clear) |
| `BootstrapAdminNoPasswordInLogsTest` | OK |
| `BootstrapAdminProfileIsolationTest` | OK |

Sin uso de `computer_electronic` / `solarfishdb` para escrituras de prueba (mocks + H2 de perfil `test`).

---

## 9. Confirmación de ausencia de escrituras en bases reales

- No se ejecutó `spring-boot:run` con perfil `bootstrap`.  
- No se creó administrador.  
- No hay INSERT/UPDATE/DELETE/DDL manual contra MySQL.  
- Restricciones R5.5.2 respetadas.

---

## 10. Riesgos pendientes

1. Ejecución concurrente maliciosa/errónea de dos operadores sigue desaconsejada (política de una ejecución).  
2. Limpieza de variables ENV sigue siendo responsabilidad del operador (documentada, no automática en el SO).  
3. El bootstrap aún no está autorizado para ejecución real.  
4. Registro público / modo exclusivo ERP siguen fuera de esta fase.

---

## Criterio de finalización

El bootstrap ahora:

- Solo puede continuar contra schema `computer_electronic` (bloqueo real).  
- Se detiene ante `solarfishdb` u otra BD.  
- Mantiene perfil aislado, BCrypt y rol `ADMIN` por nombre.  
- Tiene estrategia explícita frente a concurrencia (lock + política).

**Fin de FASE R5.5.2 — NO ejecutar el bootstrap. NO crear el administrador. Esperar autorización expresa.**
