# D2.1 — Endurecimiento del lanzador

**Fecha:** 2026-12-10  
**Proyecto:** `computerElectronicBootstrapDesktop` 0.1.0-d2.1  
**Backend modificado:** no  
**JAR real del backend ejecutado:** no  
**Perfil bootstrap real:** no activado  
**MariaDB contactada:** no  
**Usuarios creados:** no  
**Botón Inicializar sistema:** deshabilitado

## Resultado

El proceso hijo ya no hereda el entorno del padre. `ProcessEnvironmentFactory` vacía la copia de `ProcessBuilder` y escribe solo la lista blanca. La interfaz recibe el mensaje operativo del código de salida y una nota con conteos; no recibe stdout ni stderr.

`mvn clean test package` — **BUILD SUCCESS** (2026-12-10 14:45, 23 s).

- `BootstrapProcessTest`: 16 pruebas, 0 fallos
- `CredentialValidatorTest`: 8 pruebas, 0 fallos
- Total: 24 pruebas, 0 fallos, 0 errores

Las pruebas de proceso usan `ProbeProcess`. El código 0 de esa sonda significa que el entorno aislado cumplió las comprobaciones, no que se haya creado un administrador.

## Qué cambió

`ProcessBuilder.environment()` nace como copia del padre. Antes se añadían las claves del asistente y, al final, se borraban cuatro secretos. Todo lo demás seguía en el hijo. Ahora el mapa se reconstruye.

La salida se consume en dos hilos, con tope de 200 líneas y 512 caracteres leídos por línea, y se descarta. Un secreto impreso por el hijo no depende de una expresión regular para quedar fuera de la pantalla: el texto no entra en `ProcessExecutionResult`.

El `AtomicBoolean` se suelta en `finally` después de un fallo de arranque, un tiempo agotado, una espera interrumpida o la falta de `SystemRoot`. Al agotar el tiempo se llama a `destroyForcibly`, se espera el cierre y se cierran los lectores. No hay bloqueo por archivo ni escritura en base de datos.

## Matriz de variables

El hijo recibe estas claves y ninguna otra.

| Variable | Origen | Motivo |
| --- | --- | --- |
| `SystemRoot` | Copia del padre. Si falta, se usa `WINDIR`. Si no hay ninguna, el lanzamiento se rechaza. | Sin ella Java en Windows no localiza el sistema. |
| `WINDIR` | Copia, si existe | Misma carpeta de sistema para código nativo que aún la consulta. |
| `SystemDrive` | Copia, si existe | Unidad del sistema. No es una credencial. |
| `TEMP` | Copia, si existe | `java.io.tmpdir`. |
| `TMP` | Copia, si existe | Alternativa de Windows para el temporal. |
| `USERPROFILE` | Copia, si existe | `user.home`. |
| `HOMEDRIVE` | Copia, si existe | Respaldo de `user.home`. |
| `HOMEPATH` | Copia, si existe | Respaldo de `user.home`. |
| `PATH` | No se copia. Queda en `SystemRoot\System32`. | Java se invoca con ruta absoluta. El `PATH` del usuario puede apuntar a otros programas y no hace falta para este arranque. |
| `SPRING_PROFILES_ACTIVE` | Fija: `bootstrap` | El perfil no es seleccionable. |
| `CE_CONFIG_FILE` | Ruta absoluta del archivo local | El backend resuelve ahí la base, el usuario JDBC y el JWT. Esos valores no viajan como variables heredadas. |
| `BOOTSTRAP_ADMIN_USERNAME` | Formulario | `BootstrapAdminCredentialSource` la lee del entorno. |
| `BOOTSTRAP_ADMIN_EMAIL` | Formulario | Igual que el usuario. |
| `BOOTSTRAP_ADMIN_PASSWORD` | Formulario, el menor tiempo posible | El backend no acepta la contraseña por argumento. Es el único secreto que este lanzador introduce. |
| `BOOTSTRAP_ADMIN_EMAIL_OWNED` | `yes` o `no` | Condición del backend para aceptar el correo. |

Quedan fuera aunque el padre las tenga: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` y cualquier otra clave no listada. El archivo local de este equipo ya define `spring.datasource.*` y `app.security.jwt.secret` directamente, así que el perfil bootstrap no necesita esas variables de entorno. El correo no participa en la creación del administrador.

Al terminar se retiran del mapa del padre la contraseña, el usuario, el correo y `BOOTSTRAP_ADMIN_EMAIL_OWNED`. Eso no borra la copia del sistema operativo ni la del hijo.

## Pruebas nuevas

- Secreto heredado (`DB_PASSWORD`, `JWT_SECRET`, `MAIL_PASSWORD`, `TOKEN_ACCESO`) ausente en el mapa y en el proceso.
- `SystemRoot` y `TEMP` conservados; `PATH` reducido a `System32`.
- El conjunto de claves resultante cabe en la lista blanca.
- stdout y stderr a la vez: la nota dice `stdoutLineas=1` y `stderrLineas=1`, sin el texto.
- 250 líneas: `truncado=true`, `stdoutLineas=250`, sin el contenido.
- Ejecutable inexistente y falta de `SystemRoot`.
- Tiempo agotado, interrupción y nuevo lanzamiento después de cada error.
- El controlador queda libre si el envío se rechaza antes de arrancar.
- El mensaje de la interfaz es solo el del código de salida.

## Riesgos residuales

| Id | Riesgo | Situación |
| --- | --- | --- |
| R1 | `BOOTSTRAP_ADMIN_PASSWORD` sigue en el entorno del hijo mientras vive, y el `String` del padre puede permanecer hasta que el recolector lo reclame | Aceptado. El mapa se limpia al terminar. No es un borrado de memoria del sistema. |
| R2 | `CE_CONFIG_FILE` señala un archivo que contiene la base y el JWT | El archivo ya era el canal local. El hijo no recibe esos secretos como variables heredadas. Quien pueda leer el proceso y el disco puede abrir el archivo. |
| R3 | El candado es un `AtomicBoolean` de una instancia | Dos ventanas del asistente no se ven entre sí. El backend, con SKIPPED si el administrador ya existe, es la autoridad final. |
| R4 | El buffer del lector puede contener una línea unos instantes | No se copia al resultado ni a la interfaz. |
| R5 | `PATH` mínimo puede impedir una DLL que no esté junto a `java.exe` ni en `System32` | En esta máquina `java.exe` arrancó con esa ruta. El JAR de Spring no se probó. |
| R6 | El padre (el escritorio o la terminal que lo abrió) puede seguir teniendo secretos propios | No se copian al hijo. Esta fase no limpia el entorno del programa padre. |
| R7 | Conectar el botón ejecutaría el JAR real | El botón sigue deshabilitado. |

## Archivos

- `ProcessEnvironmentFactory`, `ProcessOutputReader`, `BootstrapProcessLauncher`, `BootstrapLaunchController`, `ProcessExecutionResult`
- `ProbeProcess`, `BootstrapProcessTest`
- Textos de `BootstrapFrame` y `DesktopPaths`. El botón sigue inactivo.
- `pom.xml` 0.1.0-d2.1, `README.md`, este informe

El backend, `BootstrapAdminService` y las configuraciones de producción no se modificaron.
