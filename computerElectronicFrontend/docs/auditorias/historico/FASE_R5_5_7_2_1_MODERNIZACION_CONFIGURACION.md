# FASE R5.5.7.2.1 — Modernización y endurecimiento de configuración

**Fecha:** 2026-11-23  
**Proyecto:** Computer & Electronic  
**Entorno:** PC1 — Desarrollo  
**Fase anterior:** R5.5.7.2-PRE — APROBADO CON OBSERVACIONES  
**Bootstrap ejecutado:** **NO**  
**Escrituras en BD reales:** **NINGUNA**  
**`application-prod.properties` modificado:** **NO** (ya cumplía requisitos)

---

## 1. Inventario inspeccionado

| Recurso | Resultado |
|---------|-----------|
| `application.properties` | Modernizado |
| `application-local.properties` (gitignored) | Actualizado con props obligatorias PC1 |
| `application-bootstrap.properties` | Invariantes reforzadas / docs |
| `application-prod.properties` | Conservado (ya sin defaults JDBC/JWT) |
| `application-test.properties` | H2 aislado; placeholders satisfechos |
| `.env.example` | Documentación por categoría |
| `.gitignore` | Ya ignora `.env` y `application-local.properties` |
| `pom.xml` | Sin overrides de datasource |
| `BootstrapDatasourceGuard.java` | **Sin cambios** |
| `@Value` / `@ConfigurationProperties` | Inventariados; JWT ya exigía secret |
| Docs/scripts de bootstrap | Alineados con env + `CE_CONFIG_FILE` |
| Migraciones `db/migration/V*.sql` | Comentarios históricos SOLVIX **conservados** (no son config activa) |

---

## 2. Defaults eliminados

| Antes (versionado) | Después |
|--------------------|---------|
| `DB_URL` → `…/solarfishdb` | `${DB_URL}` **sin default** |
| `DB_USERNAME` → `root` | `${DB_USERNAME}` **sin default** |
| `DB_PASSWORD` → `admin` | `${DB_PASSWORD}` **sin default** |
| `JWT_SECRET` → clave larga embebida | `${JWT_SECRET}` **sin default** |
| `ddl-auto=update` | `ddl-auto=none` |
| `sql.init.mode=always` | `sql.init.mode=never` |
| `defer-datasource-initialization=true` | `false` |

---

## 3. Propiedades modificadas / política nueva

### Datasource
- Obligatorio por env o archivo local fuera de Git.
- Sin URL JDBC implícita a bases heredadas.
- `BootstrapDatasourceGuard` sigue bloqueando cualquier schema ≠ `computer_electronic`.

### Hibernate / SQL init
- `ddl-auto=none` en default, bootstrap y prod.
- `sql.init.mode=never` — no ejecuta `data.sql`/`schema.sql` al arrancar.
- Perfil **test** conserva `create-drop` **solo** sobre H2 en memoria (`ce_test`), nunca MySQL PC1.

### Config local (CWD)
```properties
spring.config.import=optional:file:${CE_CONFIG_FILE:./application-local.properties}
```
- Preferir `CE_CONFIG_FILE` con **ruta absoluta**.
- Fallback `./application-local.properties` solo si el CWD es el módulo backend.
- Si faltan `DB_*` / `JWT_SECRET` y no hay archivo local válido → **el arranque falla** (ya no hay fallback silencioso a otra base).

### Bootstrap
Conserva: `ddl-auto=none`, `sql.init=never`, `defer=false`, `web-application-type=none`, Guard, BCrypt vía `PasswordEncoderConfig`.

### Producción
Sin cambios de comportamiento: credenciales y JWT obligatorios; DDL/init deshabilitados.

---

## 4. Referencias SOLVIX

| Acción | Detalle |
|--------|---------|
| Eliminado de config activa | Fallback JDBC y defaults heredados en `application.properties` |
| Test | H2 `solvix_test` → `ce_test`; email `test@solvix.local` → `test@computerelectronic.local` |
| Conservado deliberadamente | Comentarios en migraciones SQL históricas; menciones “no usar cuentas SOLVIX” en prod/.env como advertencia |
| No renombrado | Paquetes Java, tablas, columnas (fuera de alcance) |

---

## 5. Variables de entorno por perfil

| Variable | default/local | bootstrap | prod | Notas |
|----------|---------------|-----------|------|-------|
| `DB_URL` | Obligatoria | Obligatoria | Obligatoria | CE: `…/computer_electronic` |
| `DB_USERNAME` / `DB_PASSWORD` | Obligatorias | Obligatorias | Obligatorias | |
| `JWT_SECRET` | Obligatoria | Obligatoria | Obligatoria | |
| `CE_CONFIG_FILE` | Opcional | Opcional | — | Ruta absoluta a local |
| `MAIL_*` | Opcional | Opcional | Recomendada si hay correo | Sin defaults de secreto |
| `BOOTSTRAP_ADMIN_*` | — | Solo bootstrap | — | Temporales; ownership=`yes` |
| `SPRING_PROFILES_ACTIVE` | — | `bootstrap` | `prod` | |

Documentado en `.env.example` (sin valores secretos).

---

## 6. Pruebas ejecutadas

```text
mvn -q -Dtest="ConfigurationHardeningTest,ConfigurationEffectiveTestProfileTest,BootstrapSecurityContextTest,BootstrapAdminProfileIsolationTest,BootstrapAdminServiceTest,BootstrapDatasourceGuardTest,BootstrapAdminRunnerExceptionMappingTest,BootstrapAdminCredentialSourceTest,BootstrapAdminNoPasswordInLogsTest,BootstrapAdminTransactionalRollbackTest,JwtAuthFilterTest,AuthRateLimiterTest,ClientIpResolverTest,ControllerUsuarioSecurityTest,ControllerRolUsuarioSecurityTest,CuentaSecurityContextTest" test
```

**Resultado:** exit code `0`.

| # | Criterio | Resultado |
|---|----------|-----------|
| 1 | Sin URL JDBC / placeholder sin valor → no arranca | OK |
| 2 | Sin fallback JDBC a solarfish en properties versionadas | OK |
| 3 | `ddl-auto=none` versionado | OK |
| 4 | `sql.init.mode=never` versionado + efectivo en test | OK |
| 5 | Invariantes bootstrap | OK |
| 6 | Guard bloquea otros schemas | OK (suite bootstrap) |
| 7 | BCrypt en bootstrap | OK |
| 8 | `SecurityFilterChain` en perfil normal/test | OK |
| 9 | Prod sin defaults débiles (asserción classpath) | OK |
| 10 | Regresión JWT / rate-limit / controladores | OK |

Bases usadas: **H2 de test / mocks**. No se modificó `computer_electronic` ni `solarfishdb`.

---

## 7. Archivos modificados

| Archivo | Acción |
|---------|--------|
| `src/main/resources/application.properties` | Endurecido |
| `src/main/resources/application-bootstrap.properties` | Docs/invariantes |
| `application-local.properties` | Props obligatorias PC1 (gitignored) |
| `.env.example` | Documentación ampliada |
| `src/test/resources/application-test.properties` | H2 CE + placeholders |
| `config/ConfigurationHardeningTest.java` | **Nuevo** |
| `config/ConfigurationEffectiveTestProfileTest.java` | **Nuevo** |
| Este informe | **Nuevo** |

## 8. Conservados deliberadamente

- `BootstrapDatasourceGuard` (sin cambios de lógica)
- `application-prod.properties` (sin edición)
- `PasswordEncoderConfig` / `SecurityConfig` condicional Servlet (R5.5.7.1)
- `data.sql` (ya no se ejecuta automáticamente)
- Migraciones SQL históricas
- Respaldo `computer_electronic_20261120_205257.sql`

---

## 9. Riesgos residuales

| Riesgo | Severidad | Mitigación |
|--------|-----------|------------|
| Fallback `./application-local` aún depende del CWD si no hay `CE_CONFIG_FILE` | BAJO/MEDIO | Usar `CE_CONFIG_FILE` absoluto; sin local+env el arranque falla |
| Password local en archivo gitignored | BAJO | No versionado; preferir env en máquinas compartidas |
| `create-drop` solo en perfil test/H2 | Aceptado | Aislado; no toca MariaDB PC1 |
| SMTP host default `smtp.gmail.com` | BAJO | Sin credenciales; fail-closed |

---

## 10. Veredicto

### **APROBADO**

Cumple los criterios de aceptación: sin fallback JDBC heredado, sin passwords/JWT versionados por defecto, sin DDL/init automáticos en perfiles operativos, configuración explícita obligatoria, bootstrap y prod protegidos, pruebas OK.

**No ejecutar el Bootstrap ni crear el administrador en esta fase.**

---

## Cierre

Fase R5.5.7.2.1 completada. Esperar revisión.
