# D2 — Lanzador del proceso Bootstrap

**Fecha:** 2026-12-10  
**Proyecto:** `computerElectronicBootstrapDesktop` 0.1.0-d2  
**Backend modificado:** no  
**JAR real del backend ejecutado:** no  
**MariaDB contactada:** no  
**Usuarios creados:** no  
**Botón Inicializar sistema:** deshabilitado

## Resultado

El escritorio ya puede preparar, lanzar, vigilar y traducir el resultado de un proceso hijo. Las pruebas usan `ProbeProcess`, un programa Java de prueba. No invocan el JAR de Spring Boot ni el perfil real contra la base de datos.

`mvn clean test package` — **BUILD SUCCESS** (2026-12-10 14:34, 24 s).

- `BootstrapProcessTest`: 12 pruebas, 0 fallos
- `CredentialValidatorTest`: 8 pruebas, 0 fallos
- Total: 20 pruebas, 0 fallos, 0 errores

## Arquitectura

El proyecto de escritorio sigue en Java 21, Swing y Maven. No incorpora Spring Boot.

El comando de producción queda fijo:

```text
java -jar <backend.jar> --spring.profiles.active=bootstrap
```

No hay selector de perfil ni de base de datos. El esquema permitido sigue siendo responsabilidad de `BootstrapDatasourceGuard` en el backend, que esta fase no modifica.

`BootstrapProcessLauncher.launch` bloquea hasta que el hijo termina o vence el tiempo. `BootstrapLaunchController` lo envía a un hilo demonio (`bootstrap-desktop-launcher`) para que, en una fase posterior, Swing no se congele. Ese controlador no está conectado al botón.

## Flujo

```mermaid
flowchart TD
    A[Formulario Swing] -->|botón sigue deshabilitado| B[BootstrapLaunchController]
    B -->|hilo distinto al de Swing| C[BootstrapProcessLauncher.launch]
    C --> D{Rutas existentes}
    D -->|no| E[BootstrapLaunchException]
    D -->|sí| F{Ya hay un lanzamiento}
    F -->|sí| E
    F -->|no| G[BootstrapCommand perfil bootstrap]
    G --> H[ProcessEnvironmentFactory]
    H --> I[ProcessBuilder.start]
    I --> J[ProcessOutputReader en paralelo]
    J --> K{waitFor dentro del tiempo}
    K -->|no| L[destroyForcibly y FAILED]
    K -->|sí| M[BootstrapExitInterpreter]
    M --> N[ProcessExecutionResult]
    L --> O[scrub del mapa y running=false]
    N --> O
```

Códigos:

| Exit | Estado | ¿Creó un administrador nuevo? |
| --- | --- | --- |
| 0 | CREATED | sí |
| 2 | SKIPPED | no |
| 1 | FAILED | no |
| otro | UNEXPECTED | no |

SKIPPED informa que ya existía un administrador. No se presenta como creación.

## Clases

- `LaunchRequest` — Java, JAR, archivo local, directorio de trabajo, credenciales y tiempo de espera. Sin campo de perfil.
- `BootstrapCommand` — arma solo el comando con `--spring.profiles.active=bootstrap`.
- `ProcessEnvironmentFactory` — escribe el entorno del hijo y retira claves sensibles del mapa al terminar.
- `BootstrapProcessLauncher` — valida rutas, impide un segundo lanzamiento, arranca el proceso y devuelve el resultado.
- `ProcessOutputReader` — vacía stdout y stderr mientras el proceso vive, corta a 200 líneas y redacta líneas con pinta de secreto.
- `BootstrapExitInterpreter` — traduce el código de salida.
- `ProcessExecutionResult` — código, estado, mensaje para la interfaz y nota técnica ya redactada.
- `BootstrapLaunchController` — puente listo para Swing, sin cablear el botón.
- `ProbeProcess` — solo en pruebas.

## Seguridad

- `ProcessBuilder` con lista de argumentos. La contraseña no entra en la línea de comandos.
- Perfil forzado a `bootstrap` en el argumento y en `SPRING_PROFILES_ACTIVE`.
- Las rutas se comprueban antes de `start`.
- Un `AtomicBoolean` rechaza una segunda ejecución en el mismo lanzador.
- La contraseña pasa de `char[]` a `String` porque el mapa de entorno solo acepta texto. El arreglo se pone a cero enseguida.
- En `finally` se quitan `BOOTSTRAP_ADMIN_PASSWORD`, `DB_PASSWORD`, `JWT_SECRET` y `MAIL_PASSWORD` de ese mapa.
- No se crean archivos temporales con la contraseña y no se registra el entorno.
- La salida se redacta si la línea contiene `BOOTSTRAP_ADMIN_PASSWORD` o un patrón `password|passwd|secret|token|jwt` seguido de `=` o `:`.

### Límite del entorno

Las variables de entorno no son un canal aislado. Otro proceso del mismo usuario, un volcado o el propio hijo pueden verlas mientras el proceso vive.

Quitar la clave del mapa de `ProcessBuilder` solo suelta la referencia de ese mapa en el proceso padre. No borra la copia que el sistema operativo entregó al hijo, ni otras copias que el runtime conserve hasta que el recolector de basura reclame el `String`. Esta fase no afirma lo contrario.

El hijo hereda además el entorno del escritorio. Si más adelante el operador define `DB_PASSWORD` para el backend, viajará con el proceso. D2 no la imprime ni la escribe en un archivo.

## Interfaz

`Inicializar sistema` permanece `setEnabled(false)`. El texto visible dice que el lanzador está preparado y que la ejecución real sigue deshabilitada. El estado del motor es: «Motor Bootstrap: lanzador preparado, sin ejecutar».

Revisar datos sigue siendo solo validación local.

## Pruebas

Cubren exit 0, 2, 1 y 9; el comando con perfil único y sin argumentos de contraseña; el entorno `bootstrap` y el borrado del `char[]`; rutas y directorio inexistentes; rechazo de un segundo lanzamiento; redacción de la salida; truncado a 200 líneas; tiempo de espera agotado; y un ejecutable que no existe.

Ningún caso usa `computer-electronic-0.0.1-SNAPSHOT.jar` ni abre un socket a MariaDB.

## Riesgos

| Id | Riesgo | Estado en D2 |
| --- | --- | --- |
| R1 | El entorno del hijo es visible para el sistema operativo y para el propio hijo | Aceptado y documentado. No hay archivo ni argumento con la contraseña. La clave se retira del mapa al terminar. |
| R2 | `scrub` no borra la memoria del sistema ni del proceso hijo | Documentado. No se presenta como borrado seguro. |
| R3 | `ProcessBuilder` obliga a un `String` en el mapa | La copia vive el menor tiempo posible en el padre. El `char[]` se limpia tras copiarla. |
| R4 | Dos ventanas o dos programas pueden lanzar dos bootstrap a la vez | El candado es solo dentro de una instancia del lanzador. |
| R5 | La redacción de logs es por patrón y puede dejar pasar un secreto con otro formato | El proceso de prueba no imprime la contraseña. El backend real no se ejecutó. |
| R6 | `launch` bloquea el hilo que lo llama | El controlador usa un hilo de fondo. El botón aún no lo llama, así que la interfaz no se queda congelada por este flujo. |
| R7 | Un tiempo de espera agotado mata el hijo con `destroyForcibly` | Se informa como fallo, sin tratarlo como administrador creado. |
| R8 | Conectar el botón ahora ejecutaría el JAR real | El botón sigue deshabilitado. |

## Archivos de esta fase

- `src/main/java/com/ce/bootstrap/desktop/process/` — lanzador, entorno, lectura, interpretación, resultado y controlador
- `src/test/java/com/ce/bootstrap/desktop/process/ProbeProcess.java`
- `src/test/java/com/ce/bootstrap/desktop/process/BootstrapProcessTest.java`
- `src/main/java/com/ce/bootstrap/desktop/ui/BootstrapFrame.java` — textos; el botón sigue inactivo
- `src/main/java/com/ce/bootstrap/desktop/config/DesktopPaths.java`
- `pom.xml` — versión 0.1.0-d2
- `README.md`
- `docs/D2_INFORME.md`

El backend, `BootstrapAdminService`, `application-prod.properties` y el resto de la configuración de producción no se modificaron.
