# Auditoría técnica — Bootstrap Desktop (propuesta Swing)

**Fecha:** 2026-11-23  
**Proyecto:** Computer & Electronic ERP  
**Alcance:** Solo lectura / diseño — **sin implementación**  
**Bootstrap re-ejecutado:** **NO**  
**BD modificada:** **NO**  
**Código modificado:** **NO**

---

## 1. Arquitectura actual del Bootstrap

El Bootstrap es un **perfil Spring Boot aislado** (`bootstrap`), no un endpoint HTTP.

| Capa | Responsabilidad |
|------|-----------------|
| Perfil `bootstrap` + `application-bootstrap.properties` | `web-application-type=none`, `ddl-auto=none`, `sql.init=never`, `exit-process=true` |
| `BootstrapAdminRunner` | Orquesta: Guard → credenciales → servicio → exit code |
| `BootstrapAdminCredentialSource` | Env (`BOOTSTRAP_ADMIN_*`) o `System.console()` |
| `BootstrapDatasourceGuard` | Fail-fast: schema JDBC efectivo = solo `computer_electronic` |
| `BootstrapAdminService` | Validación, lock pesimista, idempotencia, BCrypt, persistencia |
| `PasswordEncoderConfig` | `BCryptPasswordEncoder` disponible sin `SecurityFilterChain` |
| `SecurityConfig` | `@ConditionalOnWebApplication(SERVLET)` — **no** carga en bootstrap |

El proceso arranca el contexto Spring completo del backend (JPA, repos, security crypto), **sin Tomcat**, ejecuta el `ApplicationRunner` y termina con `System.exit(código)`.

---

## 2. Archivos y clases involucradas

### Núcleo (perfil `bootstrap`)

| Clase / recurso | Rol |
|-----------------|-----|
| `bootstrap/BootstrapAdminRunner.java` | `ApplicationRunner`; exit 0/2/1 |
| `bootstrap/BootstrapAdminService.java` | Lógica de creación idempotente |
| `bootstrap/BootstrapDatasourceGuard.java` | Validación de schema |
| `bootstrap/BootstrapAdminCredentialSource.java` | Origen de credenciales |
| `bootstrap/BootstrapAdminCredentials.java` | Record + `clearPassword()` |
| `bootstrap/BootstrapAdminResult.java` | `CREATED` / `SKIPPED` / `FAILED` + `exitCode()` |
| `bootstrap/BootstrapAdminException.java` | Runtime para forzar rollback |
| `security/PasswordEncoderConfig.java` | BCrypt compartido |
| `security/SecurityConfig.java` | Solo web Servlet |
| `repositoryRolUsuario.findByNombreRolForUpdate` | `PESSIMISTIC_WRITE` |
| `repositoryUsuario.countByRol_NombreRol` | Detección de ADMIN existente |
| `application-bootstrap.properties` | Invariantes no-web / no-DDL |
| `application.properties` | `DB_*` / `JWT_SECRET` obligatorios; import local |
| `application-local.properties` (gitignored) | Valores PC1 (fuera de Git) |

### Pruebas relevantes (referencia)

Suites bajo `src/test/.../bootstrap/` y `config/ConfigurationHardeningTest` (contexto no-web, Guard, TX, env).

---

## 3. Flujo actual de inicialización

```
mvn/java -jar  +  --spring.profiles.active=bootstrap
        │
        ▼
Spring Boot (web-application-type=none)
        │
        ▼
BootstrapAdminRunner.run()
        ├─ Guard.assertComputerElectronicOnly()     // URL efectiva DataSource
        ├─ CredentialSource.resolve()
        │     ├─ ENV BOOTSTRAP_ADMIN_*  (preferido)
        │     └─ System.console()       (fallback; suele fallar con Maven)
        ├─ Service.createFirstAdmin()   // @Transactional
        │     ├─ validate (user/email/pass/ownership)
        │     ├─ lock rol ADMIN (PESSIMISTIC_WRITE)
        │     ├─ si count(ADMIN)>0 → SKIPPED
        │     ├─ BCrypt + save usuario (activo, emailVerificado)
        │     └─ integridad → BootstrapAdminException → rollback
        ├─ clearPassword()
        └─ System.exit(0|2|1)
```

### Cómo recibe variables hoy

| Variable | Uso |
|----------|-----|
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | Datasource (o archivo vía `CE_CONFIG_FILE`) |
| `JWT_SECRET` | Obligatorio al arrancar el contexto (aunque el bootstrap no emita JWT) |
| `CE_CONFIG_FILE` | Ruta absoluta a `application-local.properties` |
| `BOOTSTRAP_ADMIN_USERNAME/EMAIL/PASSWORD/EMAIL_OWNED` | Credenciales del primer admin |

**No** se aceptan passwords por argumentos `-D` / CLI de Maven (diseño actual).

### Idempotencia (segunda inicialización)

1. `countByRol_NombreRol("ADMIN") > 0` → `SKIPPED` (exit 2).  
2. Doble chequeo antes de `save`.  
3. Lock de fila del rol + `synchronized` JVM.  
4. Unique username/email + `DataIntegrityViolationException` → rollback.

---

## 4. Riesgos técnicos y de seguridad

| ID | Riesgo | Severidad | Notas para Desktop |
|----|--------|-----------|-------------------|
| R1 | `System.console()` null bajo Maven/IDE | MEDIO | Swing **no** debe depender de consola; UI propia |
| R2 | Password en env del proceso hijo | MEDIO | Inevitable si se reutiliza el Runner actual; limpiar al terminar; **nunca** args CLI |
| R3 | Password en archivo / historial | ALTO si se hace mal | Desktop: solo memoria (`char[]` / `JPasswordField.getPassword()`) |
| R4 | Apuntar a otra BD / prod | ALTO | Mantener Guard + UI que fije/valide solo CE; no editar `application-prod` |
| R5 | Arrancar perfil `prod` por error | ALTO | Desktop: hardcode perfil `bootstrap`; no selector de prod |
| R6 | Duplicar lógica de negocio en Swing | ALTO | Prohibido; reutilizar jar/proceso backend |
| R7 | Cargar Tomcat en Desktop | MEDIO | Ya mitigado por perfil `bootstrap` |
| R8 | JWT obligatorio aunque no se use | BAJO | El contexto Spring actual lo exige; Desktop debe proveer secret de sesión o local |
| R9 | Escaneo completo de entidades al arrancar | BAJO | Coste de arranque; aceptable para herramienta one-shot |

---

## 5. Arquitectura propuesta para Bootstrap Desktop

### Principio

**Swing = orquestador / UI local.**  
**Backend bootstrap = autoridad de negocio y seguridad.**  
No embeber el ERP web ni reimplementar `BootstrapAdminService`.

### Estrategia recomendada (v1)

**Proceso hijo:** Desktop lanza el JAR del backend (o `java -cp` equivalente) con:

- `--spring.profiles.active=bootstrap`
- `spring.main.web-application-type=none` (ya en properties del perfil)
- Entorno del proceso: `DB_*`, `JWT_SECRET`, `CE_CONFIG_FILE`, `BOOTSTRAP_ADMIN_*`
- **Sin** passwords en la línea de comandos
- Lectura de **código de salida** `0` / `2` / `1` y, opcionalmente, últimas líneas de log (sin secretos)

```
┌─────────────────────────┐
│  Bootstrap Desktop      │
│  (Swing, Java 21)       │
│  - Formulario admin     │
│  - JPasswordField       │
│  - Validación UX previa │
│  - ProcessBuilder       │
└───────────┬─────────────┘
            │ env + exit code
            ▼
┌─────────────────────────┐
│  computer-electronic    │
│  JAR + profile bootstrap│
│  Guard + Service + BCrypt│
└─────────────────────────┘
            │
            ▼
     MariaDB computer_electronic
```

### Alternativas descartadas / diferidas

| Opción | Veredicto |
|--------|-----------|
| Embebido: Swing dentro del mismo JVM que Spring | Posible después; acopla UI al ciclo de vida Spring; más riesgo de fugas; **no v1** |
| Extraer módulo `bootstrap-core` compartido | Ideal a medio plazo; requiere refactor del backend; **fase posterior** |
| Llamar HTTP al backend normal | **Rechazado** (huevo-gallina; no hay admin; no debe existir endpoint bootstrap) |

### Integración sin HTTP

Ya resuelto por el perfil: `spring.main.web-application-type=none` + `SecurityConfig` condicional Servlet + `PasswordEncoderConfig` independiente.

Desktop solo debe **activar ese perfil** en el proceso hijo.

---

## 6. Estructura de directorios propuesta

Proyecto **separado** (recomendado) junto al monorepo, o módulo Maven hermano:

```text
computerElectronicBootstrapDesktop/
  pom.xml                          # Java 21, sin Spring Boot web
  README.md
  src/main/java/com/ce/bootstrap/desktop/
    BootstrapDesktopApp.java       # main + look&feel
    ui/
      BootstrapFrame.java          # ventana principal
      CredentialPanel.java         # user, email, pass, confirm, ownership
      DatasourceStatusPanel.java   # muestra solo schema (no password)
      ResultDialog.java
    process/
      BootstrapProcessLauncher.java  # ProcessBuilder
      BootstrapExitInterpreter.java  # 0/2/1 → UI
      ProcessEnvironmentFactory.java # monta env sin loguear secretos
    security/
      CharArraySupport.java        # clear arrays
      PasswordPolicyClient.java    # mirror UX de reglas (opcional; servidor manda)
    config/
      DesktopPaths.java            # CE_CONFIG_FILE, ruta jar backend
  src/main/resources/
    messages_es.properties
  scripts/
    run-bootstrap-desktop.bat
  packaging/
    jpackage-notes.md
```

Dependencias Desktop: JDK 21, Swing (incluido), opcional FlatLaf. **Sin** Spring en el proceso Swing v1.

---

## 7. Estrategia de integración

1. **Empaquetar** el backend como JAR ejecutable (ya existe patrón `spring-boot:repackage`).  
2. Desktop configura rutas: JAR backend + `application-local` absoluto (`CE_CONFIG_FILE`).  
3. Usuario completa formulario; Desktop valida UX (longitud, match pass, checkbox ownership).  
4. `ProcessBuilder`:  
   - `command`: `java -jar <backend.jar> --spring.profiles.active=bootstrap`  
   - `environment`: DB_*, JWT_SECRET, BOOTSTRAP_ADMIN_*, CE_CONFIG_FILE  
   - `directory`: opcionalmente el directorio del backend  
5. Esperar proceso; mapear exit code a mensaje UI.  
6. Limpiar `char[]` en EDT/Swing y no retener env en el proceso padre.  
7. Si exit=2: UI “Ya existe administrador” (éxito operativo / no-op).  
8. Bloquear botón tras CREATED; no ofrecer “forzar segundo admin”.

### Comunicación del resultado

| Canal | Uso |
|-------|-----|
| Exit code | **Canónico** (0/2/1) |
| stdout/stderr | Solo eventos `event=bootstrap_admin_*` (sin secretos); parseo opcional |
| Archivo de estado | Evitar en v1 (riesgo de residuos) |

---

## 8. Plan de implementación por etapas

| Etapa | Contenido | ¿Toca backend? |
|-------|-----------|----------------|
| **D0** | Esta auditoría (hecha) | No |
| **D1** | Skeleton Desktop + UI credenciales + clear `char[]` | No |
| **D2** | `ProcessLauncher` + interpretación exit codes + `.bat` | No |
| **D3** | Integración con JAR real en PC1 (manual QA, una ejecución controlada) | No* |
| **D4** | Hardening: timeout, cancel, no doble click, checklist preflight UI | No |
| **D5** (opcional) | Extraer `bootstrap-api` / desacoplar Runner de `System.exit` para API in-JVM | **Sí** |
| **D6** (opcional) | jpackage `.exe` + firma | No |

\*D3 ejecuta bootstrap **solo** con autorización explícita operativa (fuera de esta auditoría).

---

## 9. Archivos existentes que podrían modificarse **después** (no ahora)

Solo si se elige evolución D5 o mejoras de contrato:

| Archivo | Motivo posible |
|---------|----------------|
| `BootstrapAdminRunner.java` | Modo “no System.exit” / API programática para in-JVM |
| `BootstrapAdminCredentialSource.java` | Fuente “stdin JSON” / archivo descriptor efímero (evitar si env basta) |
| `application-bootstrap.properties` | Flags documentados para invocación Desktop |
| `pom.xml` (backend) | Módulo o classifier de distribución del JAR bootstrap |
| Docs R5.5.7.x | Procedimiento Desktop |

**No necesario modificar** para v1 ProcessBuilder: Guard, Service, PasswordEncoder, SecurityConfig, prod properties.

---

## 10. Distribución

| Elemento | Recomendación v1 |
|----------|------------------|
| Formato | JAR Desktop + JAR backend (o un `.bat` que conozca ambas rutas) |
| Script | `run-bootstrap-desktop.bat` (JAVA_HOME 21, rutas) |
| jpackage | Fase posterior (`.exe` Windows) |
| Java | **21+** (alineado al backend) |
| Dependencias Desktop | Solo JDK (+ UI opcional); backend aporta Spring/JPA |

---

## 11. Recomendación técnica final

1. **Tratar Bootstrap Desktop como launcher Swing**, no como segundo motor de negocio.  
2. **Reutilizar el perfil `bootstrap` existente** vía proceso hijo y códigos de salida 0/2/1.  
3. **Capturar secretos solo en UI** (`JPasswordField`); pasarlos al hijo por **environment**, nunca por args.  
4. **Mantener `BootstrapDatasourceGuard`** como autoridad del schema; la UI no debe ofrecer destinos distintos de `computer_electronic`.  
5. **No activar perfil `prod`** desde Desktop.  
6. Diferir refactor in-JVM / extracción de módulo hasta que el launcher ProcessBuilder esté validado en PC1.  
7. No implementar código hasta aprobar esta arquitectura.

### Veredicto de diseño

**APROBADO COMO DIRECCIÓN TÉCNICA (sin implementación).**  
El Bootstrap actual es suficientemente sólido (Guard, BCrypt, TX/rollback, idempotencia, no-web) para ser consumido por una UI Swing externa sin debilitar controles, siempre que la integración sea por **proceso + env + exit code**.

---

## Confirmaciones de esta auditoría

| Acción | Estado |
|--------|--------|
| Modificación de archivos de producto | **No** |
| Ejecución del Bootstrap | **No** |
| Escrituras en BD | **No** |
| Revelación de secretos | **No** |
