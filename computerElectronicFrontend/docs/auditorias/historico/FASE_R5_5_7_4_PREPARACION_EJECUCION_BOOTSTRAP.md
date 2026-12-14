# Informe R5.5.7.4 — Preparación de ejecución controlada del Bootstrap Admin

**Fecha/hora de preparación:** 2026-11-23 10:57:19 −05:00  
**Proyecto:** Computer & Electronic ERP  
**Equipo:** PC1  
**Backend:** `computerElectronicBackend`  
**Base objetivo:** `computer_electronic`  
**Motor verificado (lectura):** MariaDB 10.4.32  
**Bootstrap ejecutado en esta fase:** **NO**  
**Administrador creado:** **NO**

---

## 1. Configuración preparada

Objetivo: eliminar la dependencia del CWD fijando `CE_CONFIG_FILE` a la ruta absoluta del local, y (opcionalmente) exportar `DB_*` / `JWT_SECRET` en la sesión PowerShell.

Ruta absoluta del local:

```text
C:\Users\Jhossuan C\Documents\Computer&Electronic\computerElectronicBackend\application-local.properties
```

### 1.1 Comandos PowerShell (documentados — no ejecutados en esta fase)

Ejecutar en una sesión interactiva de PowerShell **antes** de la autorización final:

```powershell
# Directorio de trabajo explícito (recomendado además de CE_CONFIG_FILE)
Set-Location "C:\Users\Jhossuan C\Documents\Computer&Electronic\computerElectronicBackend"

# 1) Ruta absoluta al local (elimina dependencia silenciosa del CWD)
$env:CE_CONFIG_FILE = "C:\Users\Jhossuan C\Documents\Computer&Electronic\computerElectronicBackend\application-local.properties"
if (-not (Test-Path -LiteralPath $env:CE_CONFIG_FILE)) {
  throw "No existe application-local.properties en la ruta esperada."
}

# 2) Datasource explícito — solo computer_electronic (sin secretos en el historial de comandos)
$env:DB_URL = "jdbc:mysql://localhost:3306/computer_electronic"

# Usuario: escribir en la sesión (no versionar)
$env:DB_USERNAME = Read-Host "DB_USERNAME"

# Contraseña BD: entrada segura (no se muestra; no queda en el comando tipado)
$secureDbPass = Read-Host "DB_PASSWORD" -AsSecureString
$bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secureDbPass)
try {
  $env:DB_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)
}
finally {
  [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr) | Out-Null
  $secureDbPass = $null
}

# 3) JWT_SECRET — generar temporalmente si se desea override explícito del local
#    (el local ya puede aportar JWT; este bloque es opcional pero recomendado para la sesión)
$bytes = New-Object byte[] 48
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$env:JWT_SECRET = [Convert]::ToBase64String($bytes)
$bytes = $null
# No Write-Host / no log del valor
```

**Nota:** si `CE_CONFIG_FILE` apunta al local que ya define URL, usuario, password y JWT, Spring resolverá esas propiedades desde el archivo. Definir también `DB_*` / `JWT_SECRET` en el entorno refuerza la sesión y evita ambigüedad; no imprimir nunca esos valores.

---

## 2. Variables requeridas

| Variable | Obligatoria para bootstrap | Origen recomendado | Visible en informe |
|----------|----------------------------|--------------------|--------------------|
| `CE_CONFIG_FILE` | Recomendada (sí para esta preparación) | Ruta absoluta arriba | Sí (ruta) |
| `DB_URL` | Sí (explícita) | Env sesión → solo `computer_electronic` | Solo schema/nombre BD |
| `DB_USERNAME` | Sí | Env sesión / local | No el valor en logs |
| `DB_PASSWORD` | Sí | `Read-Host -AsSecureString` | **Nunca** |
| `JWT_SECRET` | Sí | Generador CSPRNG o local | **Nunca** |
| `BOOTSTRAP_ADMIN_*` | Solo si no se usa consola | Ver §3 | **Nunca** la password |
| `SPRING_PROFILES_ACTIVE` | Alternativa al `-D…profiles=bootstrap` | Preferir flag Maven documentado | — |

Perfil de ejecución futuro: **`bootstrap`**.

---

## 3. Procedimiento seguro para credenciales del administrador

Preferencia alineada con `BootstrapAdminCredentialSource`:

1. **Primera opción (recomendada en PC1):** no definir `BOOTSTRAP_ADMIN_*` y usar **`System.console()`** en una consola Windows real (`cmd.exe` / Windows Terminal), donde el proceso Java pueda leer username, email, password oculta, confirmación y `yes` de ownership.  
2. **Segunda opción:** variables de entorno de **sesión** (`BOOTSTRAP_ADMIN_USERNAME`, `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PASSWORD`, `BOOTSTRAP_ADMIN_EMAIL_OWNED=yes`), con password vía `SecureString` → env, nunca en argumentos Maven ni en archivos versionados.

### Política de contraseña (Bootstrap)

- Mínimo 8 caracteres.  
- Al menos una mayúscula, una minúscula, un dígito y un carácter especial.  
- **No** reutilizar contraseñas de intentos fallidos previos.  
- Ownership del correo: exactamente **`yes`** (`BOOTSTRAP_ADMIN_EMAIL_OWNED=yes` o respuesta de consola).

### Ejemplo env (solo estructura — no pegar secretos en chat/tickets)

```powershell
$env:BOOTSTRAP_ADMIN_USERNAME = Read-Host "Bootstrap username"
$env:BOOTSTRAP_ADMIN_EMAIL = Read-Host "Bootstrap email"
$sec = Read-Host "Bootstrap password" -AsSecureString
$b = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($sec)
try { $env:BOOTSTRAP_ADMIN_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($b) }
finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($b) | Out-Null; $sec = $null }
$env:BOOTSTRAP_ADMIN_EMAIL_OWNED = "yes"
```

No almacenar estas variables en `.env` versionado ni en scripts del repositorio.

---

## 4. Comprobaciones finales (solo lectura)

Estado verificado en esta fase (2026-11-23 10:57):

| Comprobación | Resultado |
|--------------|-----------|
| Conexión / `DATABASE()` | `computer_electronic` |
| Tablas BASE | **33** |
| Roles | **1=ADMIN**, **2=USUARIO** |
| Usuarios totales | **0** |
| Usuarios ADMIN | **0** |
| Respaldo `…20261120_205257.sql` | Existe, **49 394** bytes |
| Proceso Bootstrap activo | **Ninguno** |

### Comandos de re-verificación (documentados; reutilizables antes de autorizar)

```powershell
# Respaldo
Get-Item "C:\Users\Jhossuan C\Documents\Computer&Electronic\backups\computer_electronic\computer_electronic_20261120_205257.sql" |
  Select-Object FullName, Length, LastWriteTime

# MariaDB solo lectura (usar SecureString para la clave; no Echo)
# mysql -u <user> computer_electronic -e "SELECT DATABASE(); SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA='computer_electronic' AND TABLE_TYPE='BASE TABLE'; SELECT COUNT(*) FROM usuarios; SELECT id_rol,nombre_rol FROM roles;"

# Procesos bootstrap
Get-CimInstance Win32_Process | Where-Object {
  $_.CommandLine -match 'profiles=bootstrap|profiles\.active=bootstrap'
} | Select-Object ProcessId, Name
```

---

## 5. Comando de ejecución documentado

**No ejecutado en R5.5.7.4.**

Desde `computerElectronicBackend`, con la sesión preparada (§1–§3):

```powershell
Set-Location "C:\Users\Jhossuan C\Documents\Computer&Electronic\computerElectronicBackend"
mvn -q spring-boot:run "-Dspring-boot.run.profiles=bootstrap"
```

Códigos de salida esperados (referencia): `0` CREATED · `2` SKIPPED · `1` FAILED.  
Si el resultado no es `CREATED`, **no** reintentar automáticamente.

---

## 6. Limpieza de variables

Ejecutar **siempre** al terminar (éxito o fallo), en un bloque `finally`:

```powershell
try {
  # ... preparación + (futura) ejecución autorizada ...
}
finally {
  foreach ($name in @(
    'DB_PASSWORD','DB_USERNAME','DB_URL','JWT_SECRET','CE_CONFIG_FILE',
    'BOOTSTRAP_ADMIN_PASSWORD','BOOTSTRAP_ADMIN_USERNAME',
    'BOOTSTRAP_ADMIN_EMAIL','BOOTSTRAP_ADMIN_EMAIL_OWNED',
    'SPRING_PROFILES_ACTIVE'
  )) {
    Remove-Item "Env:$name" -ErrorAction SilentlyContinue
  }
}
```

Cerrar la ventana de terminal tras la limpieza si se usó consola interactiva.

---

## 7. Riesgos pendientes

| ID | Riesgo | Mitigación |
|----|--------|------------|
| R-01 | Ejecutar Maven sin `CE_CONFIG_FILE` / desde otro CWD | Fijar `CE_CONFIG_FILE` y `Set-Location` al backend |
| R-02 | Password en historial si se usa texto plano | Solo `SecureString` o `System.console()` |
| R-03 | Reintento tras `FAILED`/`SKIPPED` | Una sola ejecución autorizada; no automatizar reintentos |
| R-04 | Working tree Git con cambios sin commit | Trazabilidad; no bloquea si se usa este árbol, pero conviene constancia |
| R-05 | Confundir esta preparación con autorización | Esta fase **no** autoriza el Bootstrap |

---

## Veredicto

### **LISTO PARA AUTORIZACIÓN FINAL.**

Condiciones técnicas y de procedimiento documentadas; verificaciones de lectura coherentes con R5.5.7.3; sin dependencia obligatoria del CWD si se aplica `CE_CONFIG_FILE`.

**No ejecutar el Bootstrap ni crear el administrador hasta una autorización explícita posterior.**
