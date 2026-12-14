# FASE R5.5.4 — Endurecimiento transaccional del Bootstrap

**Fecha:** 2026-11-20  
**Proyecto:** Computer & Electronic  
**Entorno:** PC1 — Desarrollo  
**Fase anterior:** R5.5.3 (APROBADO CON OBSERVACIONES — R-02 captura dentro de `@Transactional`)  
**Bootstrap ejecutado:** **NO**  
**Escrituras en MySQL real (`computer_electronic` / `solarfishdb`):** **NINGUNA**

---

## 1. Diagnóstico original

R5.5.3 observó que `BootstrapAdminService.createFirstAdmin` (método `@Transactional`) capturaba excepciones de persistencia/bloqueo y las convertía en `BootstrapAdminResult.FAILED` **dentro** del límite transaccional.

En Spring, el rollback por defecto se dispara cuando una **runtime exception sale** del método `@Transactional`. Si la excepción se absorbe y el método retorna normalmente, el gestor puede **hacer commit** de la transacción (incluso vacía o con escrituras parciales si las hubiera).

Escenarios afectados antes de esta fase:

| Caso | Antes | Riesgo |
|------|-------|--------|
| `PessimisticLockingFailureException` | catch → `FAILED` | Commit de TX sin rollback marcado |
| `DataIntegrityViolationException` en `save` | catch → `FAILED` | Commit accidental si hubiera estado sucio |
| Validación / SKIPPED / rol ausente | return `FAILED`/`SKIPPED` | Sin escritura → OK (sin cambio necesario) |

---

## 2. Archivos modificados / creados

| Archivo | Cambio |
|---------|--------|
| `bootstrap/BootstrapAdminException.java` | **Nuevo** — runtime segura para forzar rollback |
| `bootstrap/BootstrapAdminService.java` | Lock/integridad **propagan**; sin swallow de persistencia |
| `bootstrap/BootstrapAdminRunner.java` | Captura excepciones **fuera** de TX → `FAILED`; `lastResult` |
| Tests unitarios bootstrap | Ajustados a propagación |
| `BootstrapAdminRunnerExceptionMappingTest.java` | **Nuevo** — mapeo Runner → FAILED |
| `BootstrapAdminTransactionalRollbackTest.java` | **Nuevo** — H2 mínimo + rollback |
| Este informe | — |

**Preservados sin cambio funcional:** `BootstrapDatasourceGuard`, `PESSIMISTIC_WRITE`, BCrypt, `char[]` + `finally`, perfil `bootstrap`, `ddl-auto=none`, `sql.init.never`, exit codes 0/2/1, frontend, prod, roles/marketplace.

---

## 3. Corrección aplicada

### Criterio elegido

Excepciones de negocio/persistencia **salen** del método `@Transactional` y se capturan en el **Runner**, fuera del límite transaccional.

### Servicio (`@Transactional`)

1. `datasourceGuard.assertComputerElectronicOnly()` — propaga `BootstrapDatasourceException`.
2. Lock `findByNombreRolForUpdate` — `PessimisticLockingFailureException` → `BootstrapAdminException`.
3. `save` — `DataIntegrityViolationException` → `BootstrapAdminException`.
4. Resultados esperados sin escritura residual (`SKIPPED`, validación `FAILED`, rol ausente) siguen como **return** normal.
5. `credentials.clearPassword()` permanece en `finally`.

### Runner

Captura, en orden:

1. `BootstrapDatasourceException` → `FAILED` (mensaje del guard).
2. `BootstrapAdminException` → `FAILED` (mensaje sanitizado).
3. `RuntimeException` → `FAILED` genérico (sin filtrar secretos al cliente/log de detalle).

Luego registra `CREATED` / `SKIPPED` / `FAILED` y aplica exit codes 0 / 2 / 1.

---

## 4. Comportamiento transaccional — antes vs después

| Aspecto | Antes (R5.5.3) | Después (R5.5.4) |
|---------|----------------|------------------|
| Límite TX | `createFirstAdmin` | Igual |
| Lock pesimista | Dentro de la misma TX | Igual |
| Fallo de lock | return `FAILED` | throw → rollback → Runner `FAILED` |
| Fallo de `save` | return `FAILED` | throw → rollback → Runner `FAILED` |
| Guard | return `FAILED` (servicio) | throw (servicio y/o Runner) |
| Admin existente | `SKIPPED` | Igual |
| Creación OK | `CREATED` | Igual |

Flujo:

```
Runner
  ├─ Guard (pre-negocio)
  ├─ Credenciales
  └─ service.createFirstAdmin  [@Transactional]
        ├─ Guard
        ├─ PESSIMISTIC_WRITE (rol ADMIN)
        ├─ checks / save
        └─ throw BootstrapAdminException | RuntimeException  →  ROLLBACK
  └─ catch → BootstrapAdminResult.FAILED  (fuera de TX)
```

---

## 5. Pruebas ejecutadas y resultados

**Comando** (PowerShell; comillas en `-Dtest`):

```text
mvn -q -Dtest="BootstrapAdminServiceTest,BootstrapDatasourceGuardTest,BootstrapAdminRunnerExceptionMappingTest,BootstrapAdminTransactionalRollbackTest,BootstrapAdminCredentialSourceTest,BootstrapAdminNoPasswordInLogsTest" test
```

**Resultado:** exit code `0` (todas OK).

| # | Criterio | Evidencia |
|---|----------|-----------|
| 1 | CREATED | `BootstrapAdminServiceTest` + H2 IT |
| 2 | SKIPPED si ADMIN existe | Idem + H2 IT |
| 3 | Error persistencia → rollback | throw `BootstrapAdminException` + H2 TX template |
| 4 | Error post-save → sin parciales | H2: RuntimeException tras `saveAndFlush` → 0 filas |
| 5 | Sin rol ADMIN → sin escrituras | Unit + H2 |
| 6 | Guard → sin negocio | Unit + Guard test + H2 |
| 7 | Runner → FAILED | `BootstrapAdminRunnerExceptionMappingTest` |
| 8 | Idempotencia | Unit concurrencia + H2 segundo intento |
| 9 | `PESSIMISTIC_WRITE` | Anotación en `repositoryRolUsuario` |
| 10 | `clearPassword` en `finally` | Unit (éxito, lock, integridad) |

Base usada en IT: **H2 embebido** `jdbc:h2:mem:computer_electronic_bootstrap_tx` (solo entidades AccesModel).

---

## 6. Confirmación: sin escrituras en bases reales

- No se activó el perfil `bootstrap` contra MySQL.
- No se ejecutó `BootstrapAdminRunner` en entorno real.
- No se creó el primer administrador.
- No hubo conexiones de prueba a `computer_electronic` ni `solarfishdb`.
- No se ejecutaron migraciones ni scripts SQL.

---

## 7. Riesgos residuales

| Riesgo | Severidad | Notas |
|--------|-----------|--------|
| `String` temporal para BCrypt | BAJO | Inherente a la API |
| Limpieza ENV PowerShell | BAJO/MEDIO operativo | Documentado en `application-bootstrap.properties` |
| Concurrencia multi-proceso e2e en MySQL | — | Pendiente de autorización explícita |
| Validación `FAILED` retornada dentro de TX | BAJO | Sin escrituras previas en esos caminos |

---

## 8. Veredicto final

### **APROBADO**

Integridad transaccional verificada: los errores de persistencia/bloqueo salen del método `@Transactional`, provocan rollback, y el Runner traduce a `FAILED` fuera del límite transaccional. Controles de R5.5.3 preservados.

**Este veredicto no autoriza ejecutar el bootstrap ni crear el primer administrador.**

---

## Cierre

Fase R5.5.4 completada. Esperar nuevas instrucciones.

**DETENERSE — sin ejecución real del bootstrap.**
