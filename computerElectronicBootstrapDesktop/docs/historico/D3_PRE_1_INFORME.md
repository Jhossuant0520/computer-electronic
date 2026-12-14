# D3-PRE.1 — Reconstrucción y verificación del JAR

**Fecha:** 2026-12-10  
**Veredicto:** **APTO** para continuar la preparación de D3-PRE  
**Spring Boot ejecutado:** no  
**`java -jar` ejecutado:** no  
**Perfil bootstrap activado:** no  
**MariaDB contactada:** no  
**Usuarios creados:** no  
**`application-prod.properties` modificado en esta fase:** no

Este veredicto cierra el JAR viejo. No autoriza lanzar el artefacto ni repetir el bootstrap.

## 1. Preflight

Directorio de trabajo: `computerElectronicBackend`. El `pom.xml` está presente.

Git, rama `update/computer-electronic-current-version`, con cambios ya pendientes de fases anteriores. Entre ellos, `application-prod.properties` solo tenía comentarios de correo respecto al commit. No se editó en esta fase. Su SHA-256 antes y después del empaquetado es el mismo: `A29B73C65DF0E91F6BFD68C33BD071BA5748642EF89120EF65362720ECE7361C`.

`application-local.properties` existe. Sin mostrar secretos:

| Comprobación | Resultado |
| --- | --- |
| URL | `localhost`, puerto `3306`, esquema `computer_electronic` |
| `solarfishdb` en la URL | no |
| Usuario JDBC | presente |
| Contraseña JDBC | presente; el valor no se registró |
| JWT | presente; el valor no se registró |
| `ddl-auto` | `none` |
| `sql.init.mode` | `never` |
| `defer-datasource-initialization` | `false` |

El preflight no obligó a detener la reconstrucción.

## 2. Maven

Comando: `mvn clean -DskipTests package`  
Resultado: **BUILD SUCCESS** (2026-12-10 15:07:14, 1 min 13 s).

Surefire: `Tests are skipped`. El plugin `spring-boot:3.5.16:repackage` reemplazó el JAR y dejó el artefacto delgado como `.jar.original`. No hubo `spring-boot:run`.

Advertencia de compilación, sin fallo: `MockBean` está marcado como obsoleto en una prueba de bootstrap. Los tests no se ejecutaron.

## 3. Artefacto

| Dato | Valor |
| --- | --- |
| Ruta | `computerElectronicBackend\target\computer-electronic-0.0.1-SNAPSHOT.jar` |
| Tamaño | 73 617 042 bytes |
| Fecha | 2026-12-10 15:07:14 |
| JAR delgado | `computer-electronic-0.0.1-SNAPSHOT.jar.original`, 5 819 323 bytes |
| Java | `Build-Jdk-Spec: 21` |
| Spring Boot | 3.5.16 |
| `Main-Class` | `org.springframework.boot.loader.launch.JarLauncher` |
| `Start-Class` | `ProjectRegisterComputerBackendApplication` |
| Librerías | 78 en `BOOT-INF/lib` |
| Loader | 113 entradas |
| MySQL | `mysql-connector-j-9.7.0.jar` |
| Crypto | `spring-security-crypto-6.5.11.jar` |
| H2 y DevTools | ausentes |
| Tomcat | `tomcat-embed-core-10.1.55.jar` empaquetado. El perfil bootstrap apaga el servidor. |

## 4. Clases

| Clase | En el JAR |
| --- | --- |
| `BootstrapAdminRunner.class` | sí |
| `BootstrapAdminService.class` | sí |
| `BootstrapDatasourceGuard.class` | sí |
| `BootstrapAdminCredentialSource.class` | sí |
| `PasswordEncoderConfig.class` | sí, con `BCryptPasswordEncoder` |
| `SecurityConfig.class` | sí, con `ConditionalOnWebApplication` |

## 5. Propiedades empaquetadas

| Propiedad | `application.properties` | Perfil `bootstrap` | `application-prod.properties` |
| --- | --- | --- | --- |
| Import | `optional:file:${CE_CONFIG_FILE:./application-local.properties}` | no redefine el import | no aplica a este perfil |
| `spring.datasource.url` | `${DB_URL}` sin default | no la redefine | `${DB_URL}` sin default |
| `spring.datasource.password` | placeholder sin default | no la redefine | placeholder sin default |
| `app.security.jwt.secret` | placeholder sin default | no la redefine | placeholder sin default |
| `ddl-auto` | `none` | `none` | `none` |
| `sql.init.mode` | `never` | `never` | `never` |
| `defer-datasource-initialization` | `false` | `false` | no redefinido en las líneas revisadas |
| `web-application-type` | no lo fija | `none` | no lo fija |
| `solarfishdb` | no aparece | no aparece | no aparece |
| Secreto embebido en un placeholder | no | no | no |

## 6. Riesgos que siguen abiertos

| Id | Riesgo | Efecto |
| --- | --- | --- |
| R1 | Esta fase no contó los usuarios `ADMIN` | Si la fila ya no está, un arranque real crearía otro administrador. La corrida sigue detenida. |
| R2 | El escritorio todavía no lanza este JAR | El botón **Inicializar sistema** no se habilitó. |
| R3 | Tomcat va dentro del fat JAR | Con el perfil `bootstrap` el tipo de aplicación es `none` y el servidor no debe levantarse. Eso no se probó ejecutando el JAR. |
| R4 | `application-prod.properties` ya estaba modificado en Git | Solo comentarios previos. Esta fase no lo tocó. El perfil de D3 sigue siendo `bootstrap`, no `prod`. |

## 7. Veredicto

**APTO** para seguir la preparación de D3-PRE: el JAR de `target` ya corresponde al fuente actual.

No es una autorización para `java -jar`, para el perfil bootstrap ni para conectar MariaDB. El siguiente candado, heredado de D3-PRE, es el conteo en solo lectura de usuarios con rol `ADMIN`.
