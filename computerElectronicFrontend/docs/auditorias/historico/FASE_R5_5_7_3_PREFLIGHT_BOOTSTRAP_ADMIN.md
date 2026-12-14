# Informe R5.5.7.3 — Preflight Bootstrap Admin

**Proyecto:** Computer & Electronic  
**Entorno:** PC1 — Desarrollo  
**Tipo:** Auditoría previa de solo lectura  
**Bootstrap ejecutado en esta fase:** **NO**  
**Escrituras / DDL / migraciones:** **NINGUNA**

---

## 1. Fecha y hora de auditoría

**2026-11-23 10:47:24 −05:00**

---

## 2. Estado del respaldo

| Comprobación | Resultado |
|--------------|-----------|
| Archivo | `C:\Users\Jhossuan C\Documents\Computer&Electronic\backups\computer_electronic\computer_electronic_20261120_205257.sql` |
| Existe | Sí |
| Tamaño | **49 394 bytes** (coherente con lo reportado) |
| Fecha archivo | 2026-11-20 20:52:58 |
| Destino `computer_electronic` | Sí (`CREATE DATABASE` / contenido CE) |
| `CREATE TABLE` | **33** |
| Destino `solarfishdb` | **No** (`CREATE DATABASE`/`USE` solarfish: no) |
| Cierre de dump | Sí (`Dump completed`) |

**Estado sección: APROBADO**

---

## 3. Estado de la base de datos

Consultas **SELECT** exclusivamente sobre `computer_electronic` (sin tocar `solarfishdb`).

| Elemento | Esperado | Observado |
|----------|----------|-----------|
| Base seleccionada | `computer_electronic` | `computer_electronic` |
| Motor | MariaDB 10.4.32 | **10.4.32-MariaDB** |
| Tablas BASE | 33 | **33** |
| Claves foráneas | 40 | **40** |
| Usuarios | 0 | **0** |
| Roles | 2 | **2** |
| Rol ADMIN | id=1 | **1 / ADMIN** |
| Rol USUARIO | id=2 | **2 / USUARIO** |

No hay administrador previo. Discrepancia de usuarios: **ninguna**.

**Estado sección: APROBADO**

---

## 4. Configuración efectiva

Perfil previsto para Bootstrap: **`bootstrap`** (activado solo en la ejecución autorizada futura; hoy `SPRING_PROFILES_ACTIVE=ABSENT`).

| Ítem | Estado |
|------|--------|
| `application-bootstrap.properties` | Existe |
| `application-local.properties` | Existe (gitignored) |
| `CE_CONFIG_FILE` (env) | **ABSENT** — se usaría fallback `./application-local.properties` (CWD = backend) |
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` / `JWT_SECRET` (env) | **ABSENT** |
| Equivalentes en local | URL / user / password / JWT: **presentes** (valores no mostrados) |
| JDBC schema efectivo (local) | **`computer_electronic`** (host/credenciales ocultos) |
| Defaults versionados → solarfish | **No** (sin `3306/solarfish` en `application.properties`) |
| `ddl-auto` | `none` (classpath + local) |
| `spring.sql.init.mode` | `never` (classpath + local) |
| `defer-datasource-initialization` | `false` (classpath + local) |
| Bootstrap `web-application-type` | `none` |
| `BootstrapDatasourceGuard` | Requiere schema `computer_electronic`; prohíbe `solarfishdb` |

**Estado sección: APROBADO CON OBSERVACIONES**  
Observación: dependerá del CWD del módulo backend o de definir `CE_CONFIG_FILE` / `DB_*` + `JWT_SECRET` en entorno al autorizar la ejecución.

---

## 5. Seguridad del perfil Bootstrap

Inspección estática de código (sin cambios):

| Control | Evidencia | Estado |
|---------|-----------|--------|
| `SecurityConfig` solo SERVLET | `@ConditionalOnWebApplication(SERVLET)` | OK |
| BCrypt sin `SecurityFilterChain` | `PasswordEncoderConfig` | OK |
| Sin HTTP en bootstrap | `web-application-type=none` | OK |
| Guard antes de crear admin | Runner y Service llaman `assertComputerElectronicOnly()` antes de persistir | OK |
| Rollback por excepción | `BootstrapAdminException` sale de `@Transactional`; Runner captura fuera | OK |
| Sin ruta alternativa de alta ADMIN | Beans solo `@Profile("bootstrap")`; no endpoint HTTP de bootstrap (auditorías previas) | OK |

**Estado sección: APROBADO**

---

## 6. Procesos activos

| Búsqueda | Resultado |
|----------|-----------|
| Proceso con perfil `bootstrap` / jar bootstrap | **Ninguno** |
| Maven/Java CE interferente coincidente | **Ninguno** reportado por el filtro usado |

No se detuvo ningún proceso.

**Estado sección: APROBADO**

---

## 7. Estado Git

`git status --short` (backend/frontend del monorepo): hay **modificaciones y untracked** pendientes, entre ellas:

- Cambios R5 en `application.properties`, seguridad, correo, repos.
- Untracked: paquete `bootstrap/`, `PasswordEncoderConfig`, `application-bootstrap.properties`, tests, docs de auditoría R5, `backups/`, logs.

No se realizó commit, checkout, reset, pull ni push.

**Estado sección: APROBADO CON OBSERVACIONES**  
Las piezas de Bootstrap/seguridad necesarias están en el working tree; no están necesariamente consolidadas en un commit. No bloquea la ejecución técnica si se usa este árbol de trabajo, pero conviene tenerlo presente para trazabilidad.

---

## 8. Riesgos encontrados

| ID | Severidad | Descripción |
|----|-----------|-------------|
| R-01 | BAJO/MEDIO operativo | `CE_CONFIG_FILE` y `DB_*`/`JWT_SECRET` ausentes en env; depende de `application-local` + CWD correcto |
| R-02 | BAJO | Working tree con muchos cambios sin commit |
| R-03 | INFO | Credenciales bootstrap aún no definidas (correcto hasta la autorización; usar consola/`BOOTSTRAP_ADMIN_*` entonces) |

---

## 9. Comprobaciones no realizadas y motivos

| Comprobación | Motivo |
|--------------|--------|
| Arranque real del perfil `bootstrap` | Prohibido en esta fase |
| Login / JWT / endpoint ADMIN | Posterior a CREATED; no aplica aún |
| Validación criptográfica del dump (checksum firmado) | No solicitada; integridad básica por tamaño/contenido/fin de dump |
| Inspección de `solarfishdb` | Prohibida |
| Detener procesos / restaurar backup | Prohibido |

---

## Veredicto final

### **LISTO CON OBSERVACIONES.**

La base `computer_electronic` está vacía de usuarios, con roles correctos, respaldo verificado y protecciones de configuración/seguridad alineadas con R5.5.7.1–R5.5.7.2.1. Observaciones: resolver CWD/`CE_CONFIG_FILE` al ejecutar, y tener presente el estado Git no consolidado.

**Este informe no autoriza ejecutar el Bootstrap ni crear el administrador.**
