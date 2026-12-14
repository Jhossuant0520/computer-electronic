# D1.1 — Hardening de Bootstrap Desktop

**Fecha:** 2026-11-23  
**Backend modificado:** no  
**Bootstrap ejecutado:** no  
**Base de datos:** no contactada

## Contraseñas

`CredentialValidator` ya no convierte la contraseña a `String`. Recorre el `char[]` con las mismas clases que `BootstrapAdminService.validateBootstrapPassword`:

- longitud mínima 8
- `A-Z`
- `a-z`
- `0-9`
- cualquier carácter que no sea letra ASCII ni dígito

El backend sigue usando `new String(password)` internamente. No se modificó. No hay discrepancia de política, solo de implementación en memoria.

Las copias devueltas por `getPassword()` se limpian en `finally`. Al cerrar la ventana se vacían los campos. No hay logs ni archivos con la contraseña.

## Interfaz

Se redujo el alto mínimo, el relleno y las reglas pasaron a dos columnas. La paleta y los controles se mantienen. `Inicializar sistema` sigue deshabilitado.

## Pruebas

`mvn clean test package` — **BUILD SUCCESS**.

`CredentialValidatorTest`: 8 pruebas, 0 fallos (válida, sin mayúscula, sin minúscula, sin número, sin especial, corta, confirmación distinta, nula y vacía).

Captura: `docs/capturas/d1-1-asistente.png`.

## Archivos modificados

- `src/main/java/com/ce/bootstrap/desktop/validation/CredentialValidator.java`
- `src/main/java/com/ce/bootstrap/desktop/security/CharArraySupport.java`
- `src/main/java/com/ce/bootstrap/desktop/ui/BootstrapFrame.java`
- `src/main/java/com/ce/bootstrap/desktop/ui/CredentialPanel.java`
- `src/main/java/com/ce/bootstrap/desktop/ui/DatasourceStatusPanel.java`
- `src/main/java/com/ce/bootstrap/desktop/UiCapture.java`
- `src/test/java/com/ce/bootstrap/desktop/validation/CredentialValidatorTest.java`
- `.gitignore` (nuevo)
- `docs/D1_1_INFORME.md`
- `docs/capturas/d1-1-asistente.png`
