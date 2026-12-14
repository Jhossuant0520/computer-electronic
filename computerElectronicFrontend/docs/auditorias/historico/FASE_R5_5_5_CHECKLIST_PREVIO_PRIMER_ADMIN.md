# FASE R5.5.5 — Checklist previo a la creación del primer administrador

**Fecha:** 2026-11-20  
**Proyecto:** Computer & Electronic  
**Entorno:** PC1 — Desarrollo  
**Fase anterior:** R5.5.4 — APROBADO  
**Tipo:** Auditoría operativa de solo lectura  
**Bootstrap ejecutado:** **NO**  
**Escrituras en MySQL/MariaDB:** **NINGUNA**  
**Código modificado:** **NO**

---

## 1. Resumen ejecutivo

`computer_electronic` está **técnicamente lista** para recibir el primer `ADMIN`: 33 tablas, FKs estables (40), `roles` InnoDB con `ADMIN`/`USUARIO`, `usuarios` = 0. El JDBC local apunta a CE; el `BootstrapDatasourceGuard` bloquea cualquier otro schema. El mecanismo de credenciales y el procedimiento PowerShell están documentados.

Pendientes **operativos no bloqueantes del código**, pero relevantes antes de autorizar la ejecución:

1. **No hay respaldo verificable** de `computer_electronic` en las ubicaciones inspeccionadas.  
2. **SMTP corporativo no configurado** en el entorno actual (variables `MAIL_*` ausentes; líneas de correo comentadas en local). El bootstrap **no depende** de SMTP para marcar el correo como verificado (confirmación `BOOTSTRAP_ADMIN_EMAIL_OWNED=yes`).

### Veredicto

### **LISTO CON OBSERVACIONES**

Condiciones críticas de esquema, destino JDBC, guardas, roles e idempotencia: **OK**.  
Observaciones: generar respaldo antes de ejecutar; configurar SMTP cuando se necesite registro/verificación por correo (no obligatorio para el bootstrap en sí).

**Esta fase no autoriza crear el primer administrador.**

---

## 2. Estado actual de `computer_electronic`

Consultas **solo lectura** vía cliente `mysql.exe` (MySQL Server 8.0) contra el servidor local.

| Ítem | Resultado |
|------|-----------|
| Motor / versión | **MariaDB 10.4.32** (`mariadb.org binary distribution`, Win64) — compatible con cliente MySQL 8.0 |
| Schema | Existe `computer_electronic` (`utf8mb4` / `utf8mb4_unicode_ci`) |
| Tablas BASE | **33** (coincide con R5 / R5.1 / R5.2) |
| FK | **40** (coincide con R5.1) |
| `roles` ENGINE | **InnoDB** (`utf8mb4_general_ci`, ~2 filas) |
| Roles | `1=ADMIN`, `2=USUARIO` |
| `usuarios` total | **0** |
| Usuarios con rol `ADMIN` | **0** |
| FK `usuarios` → `roles` | Presente (`FK3kl77pehgupicftwfreqnjkll`) |
| Columnas clave `usuarios` | `username` UNI, `email` UNI, `password_hash`, `activo`, `email_verificado`, `id_rol` MUL — alineadas a auditorías previas |

### Listado de las 33 tablas

`ajustes_costo_producto`, `categorias_producto`, `clientes`, `compras`, `contactos_proveedor`, `cotizaciones_comerciales`, `cotizaciones_servicio`, `cuentas_por_pagar`, `detalles_cotizacion_comercial`, `detalles_cotizacion_servicio`, `detalle_compra`, `detalle_devolucion_compra`, `detalle_devolucion_venta`, `detalle_venta`, `devoluciones_compra`, `devoluciones_venta`, `documentos_cotizacion_comercial`, `documentos_orden_servicio`, `entregas_orden_servicio`, `equipos`, `historial_estado_orden_servicio`, `movimientos_inventario`, `notificaciones`, `ordenes_servicio`, `orden_servicio_repuestos`, `pagos_cxp`, `productos`, `proveedores`, `recepciones_orden_servicio`, `roles`, `secuencias_documento`, `usuarios`, `ventas`.

**Conclusión BD:** preparada para el primer administrador. Sin diferencias inesperadas frente a R5.1/R5.2 en conteos estructurales críticos.

---

## 3. Verificación de destino JDBC

| Fuente | Destino / notas |
|--------|-----------------|
| `application.properties` | Default histórico `${DB_URL:…/solarfishdb}` + `ddl-auto=update` / `sql.init.always` — **no usar solo este archivo** |
| `application-local.properties` (gitignored, CWD `./`) | **`jdbc:mysql://localhost:3306/computer_electronic`**; `ddl-auto=none`; `sql.init.mode=never`; `fail-open=false` |
| `application-bootstrap.properties` | Refuerza `ddl-auto=none`, `sql.init.never`, `web-application-type=none`, `fail-open=false`; **no redefine URL** (hereda local/default) |
| `application-prod.properties` | Exige `DB_*` / `JWT_SECRET` sin defaults; **no activo** en local (`SPRING_PROFILES_ACTIVE` ausente) |
| Env `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | **ABSENT** en Process/User/Machine (sesión auditada) |
| `BootstrapDatasourceGuard` | Solo permite schema `computer_electronic`; bloquea `solarfishdb` y cualquier otro; usa URL JDBC **efectiva** del `DataSource` |

### Dependencia de directorio de arranque

`spring.config.import=optional:file:./application-local.properties` resuelve respecto al **directorio de trabajo** del proceso. Si se inicia Java fuera de `computerElectronicBackend` y no hay override por env, podría cargarse el default `solarfishdb` → el **Guard aborta** (no crea admin).  
**Requisito operativo:** ejecutar siempre desde `computerElectronicBackend` (o fijar `DB_URL` explícito a CE).

### Credenciales históricas SOLVIX

En la configuración activa inspeccionada (local redacted): **no** hay cuentas SOLVIX de correo ni URL a `solarfishdb` en el override local. El default versionado aún menciona `solarfishdb` como fallback; mitigado por local + Guard.

### Producción accidental

Perfil `prod` no activo. Variables obligatorias de prod ausentes. Riesgo bajo en PC1 si no se añade `--spring.profiles.active=prod`.

---

## 4. Estado del respaldo

| Criterio | Resultado |
|----------|-----------|
| Archivo de dump/backup de `computer_electronic` localizado | **No encontrado** en `Computer&Electronic` (profundidad 4) ni rutas típicas `Backups` / `backup` / `Desktop` / `D:\Backups` |
| Fecha / tamaño / formato / integridad | N/A |
| Correspondencia a CE | N/A |

### Procedimiento recomendado (NO ejecutado en R5.5.5)

PowerShell, solo cuando el operador lo autorice en otra fase:

```powershell
$ts = Get-Date -Format "yyyyMMdd_HHmmss"
$out = "C:\Users\Jhossuan C\Documents\Computer&Electronic\backups\computer_electronic_$ts.sql"
New-Item -ItemType Directory -Force -Path (Split-Path $out) | Out-Null
# Ajustar ruta del cliente mysqldump/mariadb-dump según instalación (XAMPP o MariaDB).
& "C:\xampp\mysql\bin\mysqldump.exe" -u root -p --single-transaction --routines --triggers computer_electronic | Set-Content -Encoding utf8 $out
Get-Item $out | Format-List FullName, Length, LastWriteTime
# Integridad básica: el archivo debe empezar con comentarios SQL / CREATE TABLE y mencionar computer_electronic / tablas conocidas.
```

No se generó ni importó ningún respaldo en esta fase.

---

## 5. Preparación de credenciales

| Variable | Estado en entorno auditado |
|----------|----------------------------|
| `BOOTSTRAP_ADMIN_USERNAME` | ABSENT |
| `BOOTSTRAP_ADMIN_EMAIL` | ABSENT |
| `BOOTSTRAP_ADMIN_PASSWORD` | ABSENT |
| `BOOTSTRAP_ADMIN_EMAIL_OWNED` | ABSENT |

| Control | Estado |
|---------|--------|
| Consola segura (`System.console` + `readPassword`) | Implementada como fallback |
| Password por args CLI | No; solo env o consola |
| Almacenamiento en git | No; `application-local.properties` en `.gitignore` raíz; sin secretos bootstrap versionados |
| Logs sin password/hash | Cubierto por diseño + tests R5.5.x |
| Ownership exige exactamente `yes` | `isOwnedConfirmed` → `"yes".equalsIgnoreCase(trim)` |
| Política password (8+, mayúscula, minúscula, dígito, especial) | Vigente en `BootstrapAdminService` |
| Limpieza ENV documentada | `application-bootstrap.properties` + procedimiento §7 |

**Esta fase no solicitó, introdujo, almacenó ni imprimió credenciales reales.**

---

## 6. Estado de SMTP

| Parámetro | Valor observado |
|-----------|-----------------|
| Host | Default `smtp.gmail.com` (`MAIL_HOST` ABSENT) |
| Puerto | Default `587` (`MAIL_PORT` ABSENT) |
| STARTTLS | `enable=true`, `required=true` |
| Usuario SMTP | `MAIL_USERNAME` **ABSENT**; líneas en local **comentadas** |
| Contraseña SMTP | `MAIL_PASSWORD` **ABSENT** (no se muestra valor; no hay presencia) |
| Remitente | Depende de `spring.mail.username` vacío → `EmailService` omite envío |
| Frontend verificación | `app.frontend.base-url=https://test.computerelectroniccentersas.com` |
| `app.auth.email.fail-open` | **`false`** (default, local y bootstrap) |
| Sin SMTP | Skip + return `false`; con fail-closed el registro público no marca verificado |

**Pendiente operativo:** configurar `MAIL_USERNAME` / `MAIL_PASSWORD` (App Password CE, no SOLVIX) cuando se requiera correo real.

**Bootstrap y correo:** el primer admin se crea con `emailVerificado=true` tras confirmación explícita del operador (`BOOTSTRAP_ADMIN_EMAIL_OWNED=yes`). **No depende de SMTP.**

No se enviaron correos en esta fase.

---

## 7. Procedimiento de ejecución documentado (NO ejecutar aún)

### 7.1 Comando (PowerShell)

Desde el directorio del backend:

```powershell
cd "C:\Users\Jhossuan C\Documents\Computer&Electronic\computerElectronicBackend"

try {
  $env:BOOTSTRAP_ADMIN_USERNAME = "<definir-en-autorizacion>"
  $env:BOOTSTRAP_ADMIN_EMAIL = "<definir-en-autorizacion>"
  $env:BOOTSTRAP_ADMIN_PASSWORD = "<definir-en-autorizacion>"
  $env:BOOTSTRAP_ADMIN_EMAIL_OWNED = "yes"

  # Verificar mentalmente: application-local → computer_electronic; ddl-auto=none
  mvn -q spring-boot:run "-Dspring-boot.run.profiles=bootstrap"
}
finally {
  Remove-Item Env:BOOTSTRAP_ADMIN_PASSWORD, Env:BOOTSTRAP_ADMIN_USERNAME,
    Env:BOOTSTRAP_ADMIN_EMAIL, Env:BOOTSTRAP_ADMIN_EMAIL_OWNED -ErrorAction SilentlyContinue
}
```

### 7.2 Variables requeridas

Las cuatro `BOOTSTRAP_ADMIN_*` (o consola interactiva si `System.console()` está disponible; en algunos IDE la consola puede ser `null` → preferir env).

### 7.3 Introducción segura

- Preferir variables de entorno de **sesión**.  
- No pasar password en `-D` ni argumentos.  
- No pegar secretos en tickets/chat.  
- Ownership = exactamente `yes`.

### 7.4 Códigos de salida

| Código | Significado |
|--------|-------------|
| **0** | `CREATED` |
| **2** | `SKIPPED` (ya hay ADMIN) |
| **1** | `FAILED` |

Logs: `event=bootstrap_admin_done status=CREATED|SKIPPED|FAILED`.

### 7.5 Comprobación posterior (fase autorizada, solo lectura)

```sql
SELECT u.id_usuario, u.username, u.email, u.activo, u.email_verificado,
       r.nombre_rol, LEFT(u.password_hash, 4) AS hash_prefix
FROM computer_electronic.usuarios u
JOIN computer_electronic.roles r ON u.id_rol = r.id_rol;
-- Esperado: 1 fila, ADMIN, activo=1, email_verificado=1, hash_prefix '$2a$' o '$2b$'
```

### 7.6 Evitar repeticiones accidentales

- Una sola JVM a la vez.  
- Idempotencia: segunda corrida → `SKIPPED` (exit 2).  
- No reactivar el perfil en arranques normales.  
- Limpiar ENV en `finally`.

**Confirmación R5.5.5:** este comando **no** se ejecutó.

---

## 8. Checklist de seguridad posterior (fase futura — no ejecutar ahora)

Tras autorización y creación:

1. Exactamente un usuario con rol `ADMIN`.  
2. `password_hash` BCrypt (`$2…`).  
3. `activo = true`.  
4. `email_verificado = true` (por ownership del bootstrap).  
5. Login controlado con esas credenciales.  
6. JWT válido emitido.  
7. Endpoint `ADMIN` de lectura responde autorizado.  
8. Sin token → `401` donde corresponda.

---

## 9. Riesgos y pendientes

| ID | Severidad | Descripción | Bloquea bootstrap? |
|----|-----------|-------------|--------------------|
| O-01 | MEDIO operativo | Sin respaldo verificable de CE | Recomendado resolver antes; no es fallo de código |
| O-02 | MEDIO operativo | SMTP no configurado | No para bootstrap; sí para registro/correo real |
| O-03 | BAJO | Default versionado aún apunta a `solarfishdb` | Mitigado por local + Guard |
| O-04 | BAJO | `application-local` depende del CWD | Documentado; arrancar desde backend |
| O-05 | INFO | Servidor real es MariaDB 10.4.32 (cliente MySQL 8.0) | Compatible; InnoDB OK para lock |

---

## 10. Archivos inspeccionados

- `application.properties`  
- `application-local.properties` (secretos no expuestos)  
- `application-bootstrap.properties`  
- `application-prod.properties`  
- `BootstrapDatasourceGuard.java`  
- `BootstrapAdminRunner.java`  
- `BootstrapAdminService.java`  
- `BootstrapAdminCredentialSource.java`  
- `BootstrapAdminResult.java`  
- `EmailService.java`  
- `.gitignore` (raíz monorepo)  
- Informes R5 / R5.1 / R5.2 / R5.5.x (referencia de conteos)  
- Variables de entorno del proceso (solo presencia/ausencia)

---

## 11. Confirmación de no ejecución / no escritura

| Acción | Estado |
|--------|--------|
| Perfil `bootstrap` | **No ejecutado** |
| `BootstrapAdminRunner` | **No ejecutado** |
| Creación de administrador | **No** |
| Credenciales reales | **No introducidas** |
| INSERT/UPDATE/DELETE/DDL | **No** |
| Modificación de `solarfishdb` | **No** |
| Migraciones / correos / cambios de código | **No** |

Consultas realizadas: `SELECT` / `SHOW` / `information_schema` únicamente.

---

## 12. Veredicto final

### **LISTO CON OBSERVACIONES**

Listo técnicamente para una **autorización explícita posterior**. Antes de esa autorización se recomienda: (1) generar y verificar un `mysqldump` de `computer_electronic`; (2) tener claras las credenciales admin reales solo en el momento de ejecución; (3) planear SMTP CE si se va a usar verificación por correo tras el bootstrap.

**No ejecutar el bootstrap hasta nueva instrucción explícita del usuario.**

---

## Cierre

Auditoría R5.5.5 completada. Esperar autorización separada para crear el primer administrador.
