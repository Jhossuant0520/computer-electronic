# FASE R5.5.7.2-PRE — Auditoría de configuración efectiva antes del Bootstrap

**Fecha:** 2026-11-23  
**Proyecto:** Computer & Electronic  
**Entorno:** PC1 — Desarrollo  
**Tipo:** Auditoría estática de solo lectura  
**Bootstrap ejecutado:** **NO**  
**Escrituras en BD:** **NINGUNA**  
**`application-prod.properties` modificado:** **NO**

---

## 1. Precedencia de configuración (Spring Boot 3.5)

Orden relevante (mayor gana), simplificado para este proyecto:

1. Argumentos CLI / system properties / variables de entorno (`DB_URL`, `SPRING_*`, …)  
2. Documentos **con perfil** en classpath: `application-{profile}.properties`  
3. Archivo importado `optional:file:./application-local.properties` (respecto al **CWD** del proceso)  
4. `application.properties` (defaults versionados)

`pom.xml`: **no** define datasource, `ddl-auto` ni perfiles activos.

Variables de entorno auditadas en Process/User/Machine: **todas ABSENT** para `DB_*`, `SPRING_PROFILES_ACTIVE`, `SPRING_DATASOURCE_URL`, `SPRING_JPA_HIBERNATE_DDL_AUTO`, `SPRING_SQL_INIT_MODE`, `SPRING_MAIN_WEB_APPLICATION_TYPE`, `BOOTSTRAP_ADMIN_*`, `JWT_SECRET`, `MAIL_PASSWORD`.

Por tanto, en PC1 hoy no hay overrides por entorno: gana el conjunto **perfil + local + defaults**.

---

## 2. Origen por propiedad

### 2.1 Arranque **bootstrap** (esperado: CWD = `computerElectronicBackend`, perfil `bootstrap`)

| Propiedad | Valor efectivo esperado | Origen que gana | Notas |
|-----------|-------------------------|-----------------|-------|
| `spring.profiles.active` | `bootstrap` | CLI (`-Dspring-boot.run.profiles=bootstrap` / `--spring.profiles.active`) | No fijado en archivos |
| `spring.datasource.url` | `jdbc:mysql://localhost:3306/computer_electronic` | **`application-local.properties`** | Sobrescribe default `…/solarfishdb` |
| `spring.datasource.username` | `root` (default) | `application.properties` `${DB_USERNAME:root}` | Local **no** redefine user |
| `spring.datasource.password` | *(default local; no mostrado)* | `application.properties` `${DB_PASSWORD:…}` | Local **no** redefine password; valor no publicado |
| `spring.jpa.hibernate.ddl-auto` | **`none`** | **`application-bootstrap.properties`** (+ local también `none`) | Gana sobre `update` del default |
| `spring.sql.init.mode` | **`never`** | **`application-bootstrap.properties`** (+ local `never`) | Gana sobre `always` |
| `spring.jpa.defer-datasource-initialization` | **`false`** | **`application-bootstrap.properties`** | Gana sobre `true` |
| `spring.main.web-application-type` | **`none`** | **`application-bootstrap.properties`** | Solo en perfil bootstrap |

Ninguna propiedad de mayor precedencia presente hoy (env/CLI distinto del perfil) cambia esos cuatro valores seguros del bootstrap.

### 2.2 Arranque **normal** (sin perfil; CWD correcto + local)

| Propiedad | Efectivo con local | Si **falla** el import local |
|-----------|--------------------|------------------------------|
| URL | `…/computer_electronic` | `…/solarfishdb` (**peligroso**) |
| `ddl-auto` | `none` (local) | **`update`** |
| `sql.init.mode` | `never` (local) | **`always`** |
| `defer-datasource-initialization` | `true` (default; local no lo toca) | `true` |

### 2.3 Perfil **prod** (no activo en PC1)

Exige `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` / `JWT_SECRET` sin defaults. `ddl-auto=none`, `sql.init=never`. **No inspeccionado como destino del bootstrap.**

---

## 3. Perfil Bootstrap — validación de invariantes

| Requisito | ¿Garantizado con perfil `bootstrap`? |
|-----------|--------------------------------------|
| `ddl-auto=none` | **Sí** (`application-bootstrap.properties`) |
| `sql.init.mode=never` | **Sí** |
| `defer-datasource-initialization=false` | **Sí** |
| `web-application-type=none` | **Sí** |

`application-bootstrap.properties` **no** fija `spring.datasource.url`. La URL CE depende de:

1. `application-local.properties` cargado vía `spring.config.import=optional:file:./application-local.properties`, **o**  
2. `DB_URL` en entorno, **o**  
3. Fallback versionado → `solarfishdb` → **bloqueado por `BootstrapDatasourceGuard`**.

---

## 4. Datasource y Guard

| Criterio | Resultado |
|----------|-----------|
| URL efectiva prevista (CWD backend + local) | `jdbc:mysql://localhost:3306/computer_electronic` *(sin credenciales en URL)* |
| Servidor local (lectura `VERSION()`) | **10.4.32-MariaDB** |
| Schemas presentes | `computer_electronic`, `solarfishdb` (este último **no** es destino autorizado del bootstrap) |
| `BootstrapDatasourceGuard` | Solo permite schema `computer_electronic`; bloquea `solarfishdb` y cualquier otro; usa URL JDBC **efectiva** del `DataSource` |
| Credenciales históricas SOLVIX en local | No; local solo URL CE + ddl/init seguros; mail comentado |

**Validación CE:** con el procedimiento documentado (ejecutar desde `computerElectronicBackend`), la configuración efectiva apunta a `computer_electronic` en MariaDB local. El Guard es la red de seguridad si el CWD/local fallan.

---

## 5. Importación de `application-local.properties`

```properties
spring.config.import=optional:file:./application-local.properties
```

| Hecho | Evidencia |
|-------|-----------|
| Archivo existe | `computerElectronicBackend/application-local.properties` |
| Gitignored | Sí (`.gitignore` raíz) |
| Resolución | Ruta **relativa al CWD** del proceso Java/Maven |
| CWD = backend | Local **sí** se resuelve |
| CWD = frontend / monorepo | Local **no** se resuelve (`optional` → silencio; caen defaults) |

**Riesgo operativo:** lanzar Maven desde otra carpeta hace que se ignore el local → default `solarfishdb` + `ddl-auto=update` + `sql.init=always` en arranque **normal**. En **bootstrap**, el Guard aborta antes de crear el admin (no escribe ADMIN en SF), pero el arranque normal desde CWD incorrecto sigue siendo peligroso.

---

## 6. Configuraciones peligrosas (sin cambiar aún)

| Default en `application.properties` | Riesgo | ¿Afecta bootstrap si se sigue el procedimiento? |
|-------------------------------------|--------|--------------------------------------------------|
| `ddl-auto=update` | ALTO en arranque normal sin local: Hibernate puede alterar esquema | Mitigado en bootstrap por perfil (`none`) |
| `sql.init.mode=always` | MEDIO/ALTO: puede reejecutar `data.sql` | Mitigado en bootstrap (`never`) |
| URL default `…/solarfishdb` | CRÍTICO si se usa sin local/Guard | Bootstrap: Guard **bloquea**; normal: puede apuntar a SF |
| `${DB_PASSWORD:admin}` | MEDIO (credencial débil por defecto en dev) | Operativo local; no exponer en informes |

### Correcciones mínimas **recomendadas** (no aplicadas en esta fase)

1. Cambiar el default de URL en `application.properties` a `computer_electronic` **o** eliminar el default y exigir `DB_URL` / local.  
2. Preferir `ddl-auto=none` y `sql.init.mode=never` como defaults versionados (el local ya los fija; alinear el default reduce dependencia del CWD).  
3. Documentar/automatizar: bootstrap **solo** desde `computerElectronicBackend` (o fijar `DB_URL` explícito).  
4. Opcional: en `application-bootstrap.properties`, no fijar password; sí podría añadirse un comentario o property de documentación; el Guard ya cubre el destino.

---

## 7. Matriz resumen — bootstrap listo vs observaciones

| Área | Estado |
|------|--------|
| Invariantes ddl/init/web-type del perfil bootstrap | **OK** |
| URL CE con CWD correcto + local | **OK** |
| Guard anti-`solarfishdb` | **OK** |
| Defaults peligrosos versionados | **Observación** (riesgo arranque normal / CWD) |
| Dependencia del directorio de trabajo | **Observación** |
| Prod / PC2 / Cloudflare | Fuera de alcance; no tocados |

---

## 8. Confirmaciones

| Acción | Estado |
|--------|--------|
| Bootstrap ejecutado | **No** |
| INSERT/UPDATE/DELETE/DDL | **No** |
| Uso operativo de `solarfishdb` | **No** (solo listado de schemas en lectura) |
| Cambios de código / prod / credenciales | **No** |

---

## 9. Veredicto

### **APROBADO CON OBSERVACIONES**

El perfil `bootstrap`, ejecutado desde `computerElectronicBackend` con `application-local.properties` presente, tiene configuración efectiva **segura** para crear el primer admin solo en `computer_electronic` (`ddl-auto=none`, init never, no-web, Guard activo).

Observaciones que no bloquean el bootstrap si se respeta el CWD, pero deben corregirse en una fase posterior de endurecimiento de defaults:

- Defaults versionados aún apuntan a `solarfishdb` + `ddl-auto=update` + `sql.init=always`.  
- El import local es relativo al CWD (`optional`).

**No ejecutar el Bootstrap en esta fase.** Esperar autorización explícita para retomar R5.5.7.

---

## Cierre

Auditoría R5.5.7.2-PRE completada. Detenerse.
