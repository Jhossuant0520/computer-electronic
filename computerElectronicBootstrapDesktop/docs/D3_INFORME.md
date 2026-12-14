# D3 — Integración del botón con el lanzador

**Fecha:** 2026-12-10  
**Versión:** 0.1.0-d3  
**Bootstrap real ejecutado:** no  
**MariaDB contactada:** no  
**Backend modificado:** no

## Flujo

`Inicializar sistema` queda deshabilitado hasta que el usuario, el correo, la contraseña, la confirmación y la propiedad del correo cumplen las reglas. Al pulsarlo:

1. La ventana muestra «Validando solicitud» y arma un `LaunchRequest` con la contraseña en `char[]`.
2. `BootstrapLaunchController` envía ese trabajo al hilo `bootstrap-desktop-launcher`. El hilo de Swing no espera al proceso.
3. El lanzador real usa `java -jar` sobre `computer-electronic-0.0.1-SNAPSHOT.jar`, el perfil `bootstrap`, `CE_CONFIG_FILE` apuntando a `application-local.properties` y un plazo de 3 minutos.
4. El entorno sigue la lista blanca de D2.1. No se copian `DB_PASSWORD`, `JWT_SECRET` ni `MAIL_PASSWORD`.
5. Al terminar, la ventana muestra el estado y limpia los campos de contraseña.

| Código | Estado en pantalla |
| --- | --- |
| 0 | Administrador creado |
| 2 | Inicialización omitida |
| 1 | Error de inicialización |
| Tiempo agotado | El proceso superó el tiempo permitido. |
| No arranca o se interrumpe | Mensaje fijo, sin stdout ni secretos |

El aviso permanente dice que este escritorio no abre MariaDB: la conexión la hace el backend.

## Pruebas

`mvn clean test package` — **BUILD SUCCESS** (2026-12-10 22:56, 26 s).

31 pruebas, 0 fallos:

- `LaunchTargetTest`: 1. Comprueba el JAR, el archivo local y el comando `bootstrap` sin iniciar el proceso.
- `BootstrapProcessTest`: 16. Siguen usando `ProbeProcess`.
- `BootstrapFrameIntegrationTest`: 6. Botón, hilo de Swing, CREATED, SKIPPED, FAILED, timeout, segundo arranque y limpieza.
- `CredentialValidatorTest`: 8.

## Riesgos

Pulsar el botón en la aplicación abierta sí arranca el JAR real. Si ya no hay un usuario con rol `ADMIN`, el backend crea otro. Esta fase no volvió a contar esa fila.

Dos ventanas del asistente no comparten el candado. Un fallo no muestra el log del backend: la salida cruda sigue fuera de la interfaz.
