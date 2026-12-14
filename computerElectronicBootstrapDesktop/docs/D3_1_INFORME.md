# D3.1 — Hardening y preparación para distribución

**Fecha:** 2026-12-10  
**Versión:** 0.1.0-d3.1  
**Bootstrap real ejecutado:** no  
**MariaDB contactada:** no  
**Backend modificado:** no  
**`application-local.properties` / `application-prod.properties`:** no modificados

## Arquitectura

| Pieza | Rol |
| --- | --- |
| `BootstrapProcessLock` | `FileLock` exclusivo del sistema. El archivo puede quedar en disco; el candado se suelta al cerrar el canal o al morir el proceso. |
| `OperationalLog` | Registro local con rotación. Solo eventos, códigos, duración y conteos. |
| `DesktopPaths` | Resuelve la instalación sin rutas personales. |
| `BootstrapProcessLauncher` | Combina `AtomicBoolean`, el candado del SO y el log. |
| `InitPresentation` | Mensajes operativos para JAR ausente, config ausente, Java, timeout y otra instancia. |

Orden de búsqueda del directorio base:

1. `-Dce.bootstrap.home`
2. `CE_BOOTSTRAP_HOME`
3. Carpeta del JAR del asistente
4. Directorio de trabajo actual

Bajo esa base: `backend/` con el JAR y `application-local.properties`, más `logs/`. El candado vive en `%LOCALAPPDATA%\ComputerElectronic\bootstrap-desktop.lock` cuando esa variable existe.

## Distribución recomendada

```text
ce-bootstrap-desktop/
  computer-electronic-bootstrap-desktop.jar
  scripts/run-bootstrap-desktop.bat
  backend/
    computer-electronic-0.0.1-SNAPSHOT.jar
    application-local.properties
  logs/
```

## Pruebas

`mvn clean test package` — **BUILD SUCCESS** (2026-12-10 23:49, 34 s).

**39 pruebas, 0 fallos.**

| Suite | Pruebas |
| --- | --- |
| `LaunchTargetTest` | 2 |
| `BootstrapProcessLockTest` | 2 |
| `OperationalLogTest` | 2 |
| `BootstrapProcessTest` | 17 |
| `BootstrapFrameIntegrationTest` | 6 |
| `InitPresentationTest` | 2 |
| `CredentialValidatorTest` | 8 |

Ninguna prueba abre MariaDB ni ejecuta el JAR real del backend.

## Seguridad

- El entorno del hijo sigue la lista blanca de D2.1.
- El log no guarda contraseñas, JWT, entorno ni stdout/stderr.
- Un patrón de redacción no se presenta como barrera completa: el log no recibe el texto del proceso.
- El `FileLock` cubre dos ventanas del asistente. No sustituye la idempotencia SKIPPED del backend.

## Limitaciones

- El candado es por usuario de Windows (`LOCALAPPDATA`), no entre cuentas distintas.
- Un fallo del Bootstrap no muestra el log del backend en la ventana.
- Pulsar el botón en la aplicación real sí arranca el JAR.

## Archivos principales

- `lock/BootstrapProcessLock.java`
- `logging/OperationalLog.java`
- `config/DesktopPaths.java`, `LaunchTarget.java`
- `process/BootstrapProcessLauncher.java`
- `ui/InitPresentation.java`, `BootstrapFrame.java`
- Pruebas nuevas en `lock/`, `logging/`, `config/`, `ui/`
- `scripts/run-bootstrap-desktop.bat`, `README.md`, este informe
