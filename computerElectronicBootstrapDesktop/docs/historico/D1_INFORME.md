# D1 — Informe Bootstrap Desktop

**Fecha:** 2026-11-23  
**Etapa:** solo interfaz y validación local  
**Backend modificado:** no  
**Bootstrap ejecutado:** no  
**Base de datos:** no contactada

## Compilación y pruebas

```text
mvn -q test package
```

Resultado: exit code 0.

Pruebas: `CredentialValidatorTest` (credencial válida y rechazo de datos incompletos).

Arranque verificado con:

```text
java -jar target\computer-electronic-bootstrap-desktop.jar
```

Captura: `docs/capturas/d1-asistente.png`.

## Archivos creados

- `pom.xml`
- `README.md`
- `scripts/run-bootstrap-desktop.bat`
- `src/main/java/com/ce/bootstrap/desktop/BootstrapDesktopApp.java`
- `src/main/java/com/ce/bootstrap/desktop/UiCapture.java`
- `src/main/java/com/ce/bootstrap/desktop/ui/BootstrapFrame.java`
- `src/main/java/com/ce/bootstrap/desktop/ui/CredentialPanel.java`
- `src/main/java/com/ce/bootstrap/desktop/ui/DatasourceStatusPanel.java`
- `src/main/java/com/ce/bootstrap/desktop/ui/ResultDialog.java`
- `src/main/java/com/ce/bootstrap/desktop/ui/UiTheme.java`
- `src/main/java/com/ce/bootstrap/desktop/validation/CredentialValidator.java`
- `src/main/java/com/ce/bootstrap/desktop/security/CharArraySupport.java`
- `src/main/java/com/ce/bootstrap/desktop/config/DesktopPaths.java`
- recursos `application.properties` y `messages_es.properties`
- prueba `CredentialValidatorTest`

## Comportamiento

- Formulario con usuario, correo, contraseña, confirmación y checkbox de propiedad.
- Reglas visibles en vivo (longitud, mayúscula, minúscula, número, carácter especial, coincidencia y propiedad).
- Contraseñas en `char[]`, limpiadas después de validar.
- Panel: `Motor Bootstrap: pendiente de integración`.
- `Inicializar sistema` deshabilitado. `Revisar datos` solo informa la revisión local.

## Limitaciones

D2 y D3 aún no lanzan el JAR del backend. No hay ProcessBuilder ni conexión a MariaDB.
