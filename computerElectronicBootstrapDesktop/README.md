# Computer & Electronic — Bootstrap Desktop (D3.1)

Asistente local Swing para inicializar el primer administrador.

El botón **Inicializar sistema** lanza el JAR del backend con el perfil `bootstrap`, fuera del hilo de la ventana. Un candado del sistema evita dos inicializaciones a la vez. Este programa no abre MariaDB: la conexión la hace el proceso hijo. Las pruebas automáticas no ejecutan ese JAR.

## Distribución

```text
ce-bootstrap-desktop/
  computer-electronic-bootstrap-desktop.jar
  scripts/run-bootstrap-desktop.bat
  backend/
    computer-electronic-0.0.1-SNAPSHOT.jar
    application-local.properties
  logs/
```

El asistente busca esa carpeta con `-Dce.bootstrap.home`, `CE_BOOTSTRAP_HOME`, la carpeta del JAR o el directorio de trabajo.

## Requisitos

- Java 21
- Maven 3.9+

## Ejecutar

```powershell
cd "C:\Users\Jhossuan C\Documents\Computer&Electronic\computerElectronicBootstrapDesktop"
mvn -q test package
java -jar target\computer-electronic-bootstrap-desktop.jar
```

## Qué hace el botón

- **Revisar datos:** muestra si las reglas locales se cumplen. No inicia el proceso.
- **Inicializar sistema:** se activa cuando los datos son válidos. Lanza un proceso aparte y se desactiva mientras ese proceso vive.

## Seguridad de esta etapa

Las contraseñas se leen con `JPasswordField.getPassword()` (`char[]`) y se limpian tras cada validación. No se escriben en archivos, logs ni argumentos.

Cuando una fase posterior lance el proceso, la contraseña del administrador irá en el entorno del hijo, no en la línea de comandos. El resto de secretos del padre (`DB_PASSWORD`, `JWT_SECRET`, `MAIL_PASSWORD` y cualquier otra variable no prevista) no se heredan. Quitar la clave del mapa de `ProcessBuilder` no elimina la copia del sistema operativo ni la del proceso hijo.
