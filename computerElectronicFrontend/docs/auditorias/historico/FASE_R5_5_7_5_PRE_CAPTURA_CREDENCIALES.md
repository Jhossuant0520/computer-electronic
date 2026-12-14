# R5.5.7.5-PRE — Verificación de captura interactiva de credenciales

**Fecha:** 2026-11-23  
**Archivo inspeccionado:** `BootstrapAdminCredentialSource.java`  
**Comando evaluado:** `mvn -q spring-boot:run "-Dspring-boot.run.profiles=bootstrap"`  
**Entorno de referencia:** Windows PowerShell / PC1  
**Bootstrap ejecutado:** **NO**  
**Código modificado:** **NO**

---

## 1. Cómo se obtiene `System.console()`

En `fromConsole()`:

```java
Console console = System.console();
if (console == null) {
    return Optional.empty();
}
```

- Se usa la API estándar `java.io.Console` vía `System.console()`.
- No hay wrapper propio, ni lectura por `Scanner(System.in)`, ni TTY alternativo.
- Solo si el JVM tiene consola asociada se solicitan:
  - username (`readLine`)
  - email (`readLine`)
  - password (`readPassword`)
  - confirmación de password (`readPassword`)
  - ownership (`readLine` → debe ser `yes`)

El Javadoc de la clase indica explícitamente: **preferencia por variables de entorno** (fiables en IDE/PowerShell); la consola es **fallback**.

---

## 2. Cuando `System.console()` es `null`

| Situación | Comportamiento |
|-----------|----------------|
| `console == null` | `fromConsole()` → `Optional.empty()` |
| Env también vacío | `resolve()` → `Optional.empty()` |
| Runner | `FAILED` con mensaje pidiendo `BOOTSTRAP_ADMIN_*` o consola interactiva |

No hay reintento, ni prompt por `System.in`, ni error con stack de secreto.

Con **`mvn spring-boot:run`**, el proceso Java suele ejecutarse bajo el plugin de Spring Boot (fork / redirección de streams). En Windows PowerShell e IDEs, **`System.console()` suele ser `null`**. Por tanto, el comando Maven evaluado **no garantiza** captura interactiva.

---

## 3. Lectura segura de contraseña

Sí, cuando hay consola:

- `console.readPassword("Bootstrap ADMIN password: ")`
- `console.readPassword("Confirm password: ")`

Eso oculta la entrada en terminales con `Console` real. Si no hay consola, este camino **no se ejecuta**.

---

## 4. Alternativa por variables de entorno

Sí. Orden en `resolve()`:

1. `fromEnvironment()` — `BOOTSTRAP_ADMIN_USERNAME`, `EMAIL`, `PASSWORD`, `EMAIL_OWNED`
2. Si no hay ninguna de esas (vacío total) → `fromConsole()`

Si hay **alguna** variable parcial (p. ej. solo username), **no** cae a consola: construye un `BootstrapAdminCredentials` incompleto y deja que la validación del servicio falle.

Esto es el camino **fiable** con PowerShell + Maven.

---

## 5. Entrada incompleta o inválida

| Caso | Resultado |
|------|-----------|
| Sin env y sin consola | Runner `FAILED` (sin credenciales) |
| Env incompleto | Credenciales parciales → validación del servicio → `FAILED` controlado |
| Passwords de consola no coinciden | Password `null`, owned `false` → validación → `FAILED` |
| Ownership ≠ `yes` | `emailOwnedConfirmed=false` → `FAILED` con mensaje de ownership |
| Password débil | Política bootstrap → `FAILED` |

No hay creación de admin en esos caminos.

---

## 6. Credenciales fuera de logs y argumentos Maven

| Canal | Evaluación |
|-------|------------|
| Argumentos `-D` / CLI Maven | El diseño **no** usa args para la password del admin |
| Logs del Runner/Service | Eventos sin password/hash completo (auditorías R5.5.x) |
| `clearPassword()` | Runner limpia en `finally` |
| Env en PowerShell | Visible en la sesión del proceso; hay que limpiar en `finally` (procedimiento R5.5.7.4) |

`web-application-type=none` no implica volcar secretos a HTTP (no hay servidor).

---

## 7. Compatibilidad con `spring.main.web-application-type=none`

**Compatible.** La captura de credenciales no depende del stack web Servlet.

- `ApplicationRunner` corre en proceso no-web.
- `System.console()` / `getenv` son del JVM, independientes de Tomcat/`SecurityFilterChain`.
- Tras R5.5.7.1, el contexto bootstrap no exige `HttpSecurity`.

La limitación no es el modo no-web; es la **disponibilidad de consola bajo Maven**.

---

## Limitaciones encontradas

1. **`mvn spring-boot:run` + PowerShell** no asegura `System.console() != null`.  
2. Sin consola y sin env → fallo controlado `FAILED`, no captura interactiva.  
3. Env parcial **bloquea** el fallback a consola (no mezcla ambos orígenes).  
4. Captura interactiva fiable requeriría, en la práctica, un JVM con consola real (p. ej. `java -jar …` en `cmd.exe`/Windows Terminal), **fuera** del comando Maven evaluado en este informe.  
5. Esta fase **no** ejecutó el bootstrap; la conclusión sobre Maven se basa en el código + comportamiento conocido de `System.console()` con procesos lanzados por Maven/IDE.

---

## Veredicto

### **APTO SOLO MEDIANTE VARIABLES DE ENTORNO.**

Para el comando concreto:

```text
mvn -q spring-boot:run "-Dspring-boot.run.profiles=bootstrap"
```

en Windows PowerShell, la vía interactiva por `System.console()` **no es confiable**. La vía soportada y alineada con el propio diseño del código es:

- `BOOTSTRAP_ADMIN_USERNAME`
- `BOOTSTRAP_ADMIN_EMAIL`
- `BOOTSTRAP_ADMIN_PASSWORD`
- `BOOTSTRAP_ADMIN_EMAIL_OWNED=yes`

con limpieza en `finally`, sin pasar secretos por argumentos Maven.

**No se ejecutó el Bootstrap ni se crearon usuarios.**
