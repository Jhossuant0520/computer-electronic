# computerElectronicBackend

API Spring Boot de **Computer & Electronic**: autenticación, roles, comercial, inventario, servicio técnico, notificaciones, reportes y generación de PDF.

- **Java:** 21
- **Spring Boot:** 3.5.x (parent actual del `pom.xml`)
- **Build:** Maven (`computer-electronic` / `0.0.1-SNAPSHOT`)
- **Base de datos de trabajo:** schema **`computer_electronic`** (MariaDB/MySQL). **No** conectar a `solarfishdb`.

## Perfiles

| Perfil | Uso |
|--------|-----|
| *(default)* | Desarrollo / operación local con datasource y secretos externos. |
| `test` | Suite Surefire (H2 en memoria; ver `src/test/resources/application-test.properties`). |
| `prod` | Producción: `application-prod.properties`. Secretos solo por entorno. |
| `bootstrap` | Proceso **único** de creación del primer ADMIN. Sin HTTP. Ver sección Bootstrap. |

Activación típica:

```text
--spring.profiles.active=prod
--spring.profiles.active=bootstrap
```

o `SPRING_PROFILES_ACTIVE`.

## Configuración de entorno

No hay URL JDBC ni JWT por defecto en el código versionado. El arranque falla si faltan.

### Import de archivo local

En `application.properties`:

```properties
spring.config.import=optional:file:${CE_CONFIG_FILE:./application-local.properties}
```

- **`CE_CONFIG_FILE`:** ruta absoluta preferida al `application-local.properties` (útil cuando el CWD no es la carpeta del backend).
- Si no está definida, se intenta `./application-local.properties` relativo al directorio de trabajo.
- El archivo real **`application-local.properties` está gitignored**. Usar `application-local.properties.example` como plantilla.

### Variables obligatorias (default / prod / bootstrap)

| Variable | Rol |
|----------|-----|
| `DB_URL` | JDBC hacia `computer_electronic` (ej. `jdbc:mysql://localhost:3306/computer_electronic`) |
| `DB_USERNAME` | Usuario BD |
| `DB_PASSWORD` | Contraseña BD |
| `JWT_SECRET` | Secreto de firma JWT (sin fallback versionado) |

Plantilla: [`.env.example`](.env.example). El archivo `.env` real no se versiona.

### Correo (recomendado fuera de bootstrap)

| Variable | Rol |
|----------|-----|
| `MAIL_HOST` | SMTP (ej. `smtp.gmail.com`) |
| `MAIL_PORT` | Puerto (ej. `587`) |
| `MAIL_USERNAME` | Cuenta remitente CE |
| `MAIL_PASSWORD` | App password / secreto SMTP |

En `prod`, obligatorios si hay registro o verificación por correo. Cuenta corporativa CE; no cuentas de otros productos.

### Hibernate / init

En default, prod y bootstrap:

- `spring.jpa.hibernate.ddl-auto=none`
- `spring.sql.init.mode=never`

El esquema no cambia al arrancar. Las migraciones Flyway son un comando Maven aparte (`-Pdb-migrate`). Ver [docs/database/FLYWAY.md](docs/database/FLYWAY.md). Los scripts históricos `db/migration` (V1–V19) no se ejecutan.

## Compilar y probar

```powershell
Set-Location -LiteralPath "…\computerElectronicBackend"
mvn test
mvn -DskipTests package
```

La suite unitaria usa el perfil `test` (H2). **No** requiere MariaDB ni ejecuta el bootstrap real contra producción.

Última validación preconsolidación de referencia: **509** pruebas, **0** fallos.

## Perfil `bootstrap`

Archivo: `src/main/resources/application-bootstrap.properties`.

### Qué hace

1. Arranca la JVM **sin servidor web** (`spring.main.web-application-type=none`).
2. `BootstrapDatasourceGuard` exige schema **`computer_electronic`** y **bloquea `solarfishdb`**.
3. `BootstrapAdminRunner` / `BootstrapAdminService` crean el primer ADMIN (idempotente: si ya existe, resultado SKIPPED).
4. Credenciales vía `BootstrapAdminCredentialSource` (entorno o consola).
5. Con `app.bootstrap.exit-process=true`, el proceso termina con código de salida.

### Códigos de salida

| Código | Significado |
|--------|-------------|
| `0` | CREATED |
| `2` | SKIPPED |
| `1` | FAILED |

### Credenciales (temporales)

```text
BOOTSTRAP_ADMIN_USERNAME
BOOTSTRAP_ADMIN_EMAIL
BOOTSTRAP_ADMIN_PASSWORD
BOOTSTRAP_ADMIN_EMAIL_OWNED=yes
```

No versionar. No pasar la contraseña por argumentos CLI. En PowerShell, limpiar siempre en un `finally`.

### Precauciones

- Una sola ejecución JVM a la vez (el Desktop refuerza esto con `FileLock`).
- Datasource solo por `DB_*` o archivo local / `CE_CONFIG_FILE` — sin URL implícita.
- No activar `bootstrap` en el arranque diario del API ni en despliegues web.
- Preferir el asistente `computerElectronicBootstrapDesktop` (Swing → `ProcessBuilder` → este JAR) frente a lanzamientos manuales improvisados.

Ejemplo conceptual (ajustar rutas y secretos locales; no copiar contraseñas a git):

```powershell
$env:CE_CONFIG_FILE = "C:\ruta\absoluta\application-local.properties"
$env:SPRING_PROFILES_ACTIVE = "bootstrap"
# Definir BOOTSTRAP_ADMIN_* solo para esta sesión; limpiar después.
java -jar target\computer-electronic-0.0.1-SNAPSHOT.jar
```

## Estructura útil

```text
src/main/java/.../bootstrap/     # Guard, Runner, Service, credenciales
src/main/java/.../security/      # SecurityConfig, JWT, PasswordEncoderConfig
src/main/resources/
  application.properties
  application-prod.properties
  application-bootstrap.properties
docs/backend/historico/          # Notas de fases conservadas
```

## Seguridad de configuración

- Sin passwords, JWT ni datasource reales en el repositorio.
- Ejemplos seguros: `.env.example`, `application-local.properties.example`.
- Tests de endurecimiento (`ConfigurationHardeningTest`, `BootstrapDatasourceGuardTest`) verifican ausencia de `solarfishdb` como destino permitido del bootstrap y la falta de secretos por defecto en properties versionadas.
