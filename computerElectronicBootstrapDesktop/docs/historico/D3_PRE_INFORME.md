# D3-PRE — Auditoría de preparación para la integración real

**Fecha:** 2026-12-10  
**Veredicto:** **NO APTO**  
**JAR real ejecutado:** no  
**Perfil bootstrap activado:** no  
**MariaDB contactada:** no  
**Usuarios creados:** no  
**Backend modificado:** no  
**Botón Inicializar sistema:** sigue deshabilitado

D3 no debe arrancar el JAR que hoy está en `target`. Ese archivo no contiene el backend que esta auditoría revisó en el código fuente.

## Por qué no está listo

El JAR `computer-electronic-0.0.1-SNAPSHOT.jar` se generó el **2026-11-22 22:58:35**. Después de esa hora cambiaron piezas que el arranque real necesita:

| Archivo en fuente | Modificado | Dentro del JAR |
| --- | --- | --- |
| `SecurityConfig.java` | 2026-11-22 23:19 | La clase empaquetada referencia `HttpSecurity` y no contiene `ConditionalOnWebApplication`. |
| `PasswordEncoderConfig.java` | 2026-11-22 23:19 | La clase no está en el JAR. |
| `application.properties` | 2026-11-23 10:30 | El archivo empaquetado sigue con el import `./application-local.properties`, el default de URL hacia `solarfishdb`, `ddl-auto=update` y `sql.init.mode=always`. |
| `application-bootstrap.properties` | 2026-11-23 10:30 | El perfil empaquetado sí trae `web-application-type=none`, `ddl-auto=none` y `sql.init.mode=never`. |

El escritorio envía `CE_CONFIG_FILE`. El JAR de `target` no lee esa variable: solo intenta `./application-local.properties` según el directorio de trabajo. Si ese import no se encuentra, el artefacto cae al default `solarfishdb` y a un secreto embebido en el placeholder. El código fuente actual ya no tiene esos defaults.

Ese JAR es un Spring Boot repackaged válido para Java 21, pero es el artefacto anterior al arreglo de seguridad y a la modernización de configuración. Ejecutarlo no sería la integración de D3.

## 1. Configuración del código fuente

Revisado en fuente, sin arrancar Spring.

| Pieza | Estado en fuente |
| --- | --- |
| `application.properties` | `spring.config.import=optional:file:${CE_CONFIG_FILE:./application-local.properties}`. `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` y `JWT_SECRET` son placeholders sin default. `ddl-auto=none`. `sql.init.mode=never`. |
| `application-bootstrap.properties` | Perfil de consola: sin HTTP, sin DDL, sin `data.sql`, `app.bootstrap.exit-process=true`. |
| `application-local.properties` | Presente y fuera de Git. Cubre las propiedades que el placeholder exige. |
| `application-prod.properties` | No interviene. El perfil de D3 es solo `bootstrap`. |
| BCrypt | `PasswordEncoderConfig` declara `BCryptPasswordEncoder` también sin aplicación web. |
| HTTP | `SecurityConfig` solo se carga con `@ConditionalOnWebApplication(SERVLET)`. El perfil fija `spring.main.web-application-type=none`. |
| `java -jar` | La clase de arranque es `ProjectRegisterComputerBackendApplication`. El plugin de Spring Boot está en el `pom` (parent 3.5.16, Java 21) y genera el loader `JarLauncher`. |

### Archivo local, sin valores secretos

El archivo local define valores concretos. No depende de `DB_*` ni de `JWT_SECRET` heredados.

| Propiedad | Resultado de la comprobación |
| --- | --- |
| `spring.datasource.url` | Presente. Host `localhost`, puerto `3306`, esquema `computer_electronic`. No aparece `solarfishdb`. |
| `spring.datasource.username` | Presente. |
| `spring.datasource.password` | Presente y no vacía. El valor no se registra. |
| `app.security.jwt.secret` | Presente y no vacío. El valor no se registra. |
| `spring.jpa.hibernate.ddl-auto` | `none` |
| `spring.sql.init.mode` | `never` |
| `spring.jpa.defer-datasource-initialization` | `false` |
| `app.auth.email.fail-open` | `false` |
| `DB_URL`, `DB_PASSWORD`, `JWT_SECRET`, `MAIL_*` | No están en el archivo local. |

Con el fuente actual, el import de `CE_CONFIG_FILE` sustituye los placeholders. Si el import faltara, Spring no resolvería `${DB_URL}` y el contexto caería antes del runner: no habría alta de usuario. El JAR viejo no tiene esa red de seguridad, porque sus placeholders sí traen default.

El correo no participa en el alta del administrador. `MAIL_PASSWORD` puede quedar vacío.

## 2. JAR en disco

| Dato | Valor |
| --- | --- |
| Ruta | `computerElectronicBackend\target\computer-electronic-0.0.1-SNAPSHOT.jar` |
| Versión | `0.0.1-SNAPSHOT` |
| Tamaño | 73 605 320 bytes |
| JAR delgado | `computer-electronic-0.0.1-SNAPSHOT.jar.original`, 5 808 861 bytes |
| Java de compilación | `Build-Jdk-Spec: 21` |
| Spring Boot | 3.5.16 |
| `Main-Class` | `org.springframework.boot.loader.launch.JarLauncher` |
| `Start-Class` | `ProjectRegisterComputerBackendApplication` |
| Librerías en `BOOT-INF/lib` | 78 |
| MySQL | `mysql-connector-j-9.7.0.jar` |
| H2 y DevTools | No están en el fat JAR |
| Loader | 113 entradas bajo `org/springframework/boot/loader/` |
| Tomcat | `tomcat-embed-core-10.1.55.jar` está empaquetado. El perfil `bootstrap` apaga el servidor con `web-application-type=none`. |
| Guard empaquetado | Presente. Reconoce `computer_electronic` y bloquea `solarfishdb`. |
| Java instalado | `C:\Archivos de programa\Java\jdk-21\bin\java.exe`, versión 21.0.5. No se usó para abrir el JAR. |

Repackage: sí. Contenido alineado con el fuente de D3: no.

## 3. Escritorio frente al backend

El botón no llama al lanzador. `BootstrapLaunchController` no está cableado. `Inicializar sistema` permanece `setEnabled(false)`.

| Qué envía el escritorio | Qué lee el backend en fuente | ¿Coincide? |
| --- | --- | --- |
| `java -jar <jar> --spring.profiles.active=bootstrap` | Perfil `bootstrap`, sin otro perfil | Sí, en fuente. El argumento es fijo. |
| `SPRING_PROFILES_ACTIVE=bootstrap` | Misma clave | Sí. Repite el perfil; no abre otra opción. |
| `CE_CONFIG_FILE` absoluto | `spring.config.import` del fuente | Sí en fuente. **No** en el JAR de `target`. |
| `BOOTSTRAP_ADMIN_USERNAME` | `BootstrapAdminCredentialSource` | Sí |
| `BOOTSTRAP_ADMIN_EMAIL` | Igual | Sí |
| `BOOTSTRAP_ADMIN_PASSWORD` | Igual. No va en argumentos. | Sí |
| `BOOTSTRAP_ADMIN_EMAIL_OWNED=yes` | Obligatorio para pasar la validación | Sí, si el formulario lo confirma |
| `DB_*`, `JWT_SECRET`, `MAIL_PASSWORD` | No se heredan. El archivo local cubre base y JWT. | Sí, para el fuente actual |
| `SystemRoot`, `WINDIR`, `TEMP`, `TMP`, `USERPROFILE`, `HOMEDRIVE`, `HOMEPATH` | Los necesita la JVM en Windows | Sí |
| `PATH=SystemRoot\System32` | Java se invoca con ruta absoluta | Compatible con el proceso de prueba. El JAR real no se probó. |

`DesktopPaths.suggestedBackendModule()` apunta a `Documents\Computer&Electronic\computerElectronicBackend`. Esa carpeta existe, y dentro están el JAR y el archivo local. La clase no guarda todavía la ruta del JAR ni la del archivo local: D3 tiene que construirlas.

El `&` del directorio es seguro si `ProcessBuilder` recibe la lista de argumentos. No hay que armar el comando como texto de `cmd.exe`.

Los espacios de `C:\Archivos de programa\Java\jdk-21\bin\java.exe` también van en esa lista, no en un `PATH` heredado. El hijo no usa el `PATH` del operador para encontrar Java.

### Códigos

| Exit del backend | Significado | Escritorio |
| --- | --- | --- |
| 0 | `CREATED` | Administrador creado |
| 2 | `SKIPPED_ALREADY_EXISTS` | No se creó otro usuario |
| 1 | `FAILED` | No se completó |
| otro | — | `UNEXPECTED` |

`BootstrapAdminRunner` entrega ese código a `SpringApplication.exit`. El servicio hace `SKIPPED` cuando `countByRol_NombreRol("ADMIN") > 0`, antes de `save`. La validación de usuario, correo, contraseña y `EMAIL_OWNED=yes` ocurre antes de ese conteo. Si la validación falla, el resultado es `FAILED` y no hay escritura. Si el conteo es cero, el mismo método inserta un usuario.

El escritorio no tiene un tiempo de espera de producción. Las pruebas usan cientos de milisegundos. Un arranque Spring real necesita un plazo largo. Si el plazo vence, el lanzador mata el proceso y reporta fallo aunque el hijo hubiera terminado en `SKIPPED`. La ventana peligrosa es otra: matar el proceso después de un `save` y antes del exit. Eso solo puede ocurrir si el conteo de `ADMIN` era cero.

La salida del hijo no se muestra. Un `FAILED` real se vería solo como «La inicialización no se completó.». No hay que relanzar para leer el error.

## 4. Base de datos, solo con evidencia previa

Esta auditoría no abrió MariaDB.

| Evidencia | Qué dice | Qué no dice |
| --- | --- | --- |
| R5.2 y R5.5.5 | Esquema `computer_electronic`, rol `ADMIN` presente, tabla `usuarios` en cero antes del alta. | No describe el estado de hoy. |
| Esta solicitud | El operador indica que el primer administrador ya fue creado. | No hay un informe posterior en el repositorio con un conteo nuevo. |
| Código actual | Si hay al menos un `ADMIN`, el runner sale 2 y no inserta. Si no hay ninguno, inserta. | No demuestra que la fila siga en la base. |

No se puede tratar `SKIPPED` como resultado garantizado. Si la fila ya no está, el mismo JAR crearía otro usuario.

## 5. Procedimiento propuesto

No forma parte de esta fase. No se ejecuta ahora.

1. Empaquetar de nuevo el backend (`mvn -DskipTests package`) para que `target` coincida con el fuente. No usar `spring-boot:run` ni `java -jar`.
2. Volver a leer el JAR sin ejecutarlo. Tiene que desaparecer el default `solarfishdb`, aparecer `CE_CONFIG_FILE`, existir `PasswordEncoderConfig.class` y `SecurityConfig` tiene que mencionar `ConditionalOnWebApplication`.
3. Con una autorización distinta y solo lectura, contar usuarios con rol `ADMIN`.
   - Si el conteo no es al menos 1, **detenerse**. Esa corrida crearía un usuario.
   - Si el conteo es al menos 1, el camino del código es `SKIPPED`, sin `save`.
4. Confirmar otra vez, sin imprimir secretos, que el archivo local sigue en `computer_electronic`, `ddl-auto=none` y `sql.init.mode=never`.
5. Un solo lanzamiento, con el botón todavía apagado o habilitado únicamente para ese intento y vuelto a apagar al terminar. Rutas absolutas, directorio de trabajo el módulo backend, perfil solo `bootstrap`, `EMAIL_OWNED=yes`, tiempo de espera de 180 segundos. Credenciales que cumplan la política, sabiendo que con un `ADMIN` ya existente no se guardan.
6. Cerrar el caso según el código y no reintentar:

| Resultado | Acción |
| --- | --- |
| Exit 2, `SKIPPED` | Resultado esperado. Parar. Una lectura posterior solo confirma que el conteo no cambió. |
| Exit 0, `CREATED` | Se escribió un usuario. Parar. No hay segundo intento. Revisar en lectura qué fila apareció. |
| Exit 1, `FAILED` | Parar. No relanzar para obtener el log: el escritorio no muestra stdout. Diagnosticar aparte. |
| Otro código o tiempo agotado | Tratarlo como indeterminado. Parar. Lectura del conteo antes de cualquier conclusión. |

## 6. Riesgos

| Id | Riesgo | Efecto si se ignorara |
| --- | --- | --- |
| R1 | JAR de `target` viejo | Arranque distinto al código auditado. Puede fallar por `HttpSecurity` o, si no carga el archivo local, apuntar al default `solarfishdb`. |
| R2 | `CE_CONFIG_FILE` no existe en ese JAR | El escritorio cree que fija la configuración y el proceso usa el directorio de trabajo. |
| R3 | Conteo de `ADMIN` no revalidado | Si es cero, el backend crea un usuario. |
| R4 | Validación anterior al `SKIPPED` | Credenciales inválidas dan `FAILED` sin escritura. Credenciales válidas con conteo cero dan `CREATED`. |
| R5 | Tiempo de espera corto o proceso matado tras un `save` | La interfaz puede decir fallo cuando ya hubo escritura. Con conteo previo mayor que cero esa ventana no inserta. |
| R6 | stdout descartado | Un fallo real no explica la causa en la pantalla. |
| R7 | Dos ventanas del asistente | El `AtomicBoolean` no las cubre. La idempotencia del backend es la última barrera, y solo si el `ADMIN` sigue existiendo. |
| R8 | Contraseña del administrador en el entorno del hijo | Sigue el límite ya documentado en D2.1. No se hereda `DB_PASSWORD` ni `JWT_SECRET`. |

## 7. Veredicto

**NO APTO para D3.**

El escritorio, el perfil y el archivo local del fuente sí encajan. El ejecutable que habría que lanzar no es ese fuente. Además, el estado actual de `usuarios` no está comprobado, así que una corrida podría crear otro administrador.

Hasta reconstruir el JAR, verificar su contenido sin ejecutarlo y confirmar en lectura que ya hay un `ADMIN`, la primera integración real permanece detenida.
