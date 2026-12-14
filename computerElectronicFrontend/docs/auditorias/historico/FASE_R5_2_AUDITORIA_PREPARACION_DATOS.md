# FASE R5.2 — Auditoría de preparación de datos y dependencias funcionales

**Fecha:** 2026-11-18  
**Alcance:** PC1 — desarrollo · solo lectura  
**Backend:** `computerElectronicBackend`  
**Base objetivo:** `computer_electronic`  
**Base histórica:** `solarfishdb`  
**Estado:** auditoría completada · **sin INSERT/UPDATE/DELETE/DDL · sin cambios de configuración · sin pruebas autenticadas**

---

## 1. Resumen ejecutivo

`computer_electronic` ya puede arrancar la aplicación (R5.1) con esquema ERP completo (33 tablas) y roles semilla presentes (`ADMIN`, `USUARIO`). **Falta el primer usuario administrador** para habilitar pruebas funcionales autenticadas: no hay filas en `usuarios`, y la API no permite crear un `ADMIN` sin un JWT `ADMIN` previo (problema del huevo y la gallina).

| Hallazgo | Impacto |
|----------|---------|
| Roles 1=`ADMIN`, 2=`USUARIO` ya existen | Auth lista a nivel de catálogo de roles |
| `usuarios` = 0 | Login real imposible hasta semilla controlada |
| Registro público fija `id_rol=2` | No sirve para bootstrap de admin |
| `crearUsuarioAdmin` exige `@PreAuthorize ADMIN` | No desbloquea el primer admin |
| Módulos ERP casi todos `hasRole('ADMIN')` | Sin admin no hay operación autenticada |
| Entidades solares sin tablas en CE | Residuo SOLVIX; sin controladores ni UI |
| Copiar `solarfishdb` completo | Riesgoso (PII, historial, secuencias, mezcla de propósitos) |
| Discrepancia 401/404 en consulta OT | Causa probable: `ResponseStatusException` + `/error` no público |

**Decisión bloqueada para R5.3:** cómo crear el primer administrador (SQL controlado vs copia selectiva vs bootstrap temporal), sin tocar `ddl-auto` ni `solarfishdb` de forma destructiva.

---

## 2. Estado actual de la base

### 2.1 `computer_electronic`

| Métrica | Valor |
|---------|-------|
| Tablas | 33 |
| FK | 40 |
| `roles` | 2 (`ADMIN`, `USUARIO`) |
| `usuarios` | 0 |
| Resto de tablas de negocio | 0 filas |

Tablas presentes: ERP comercial + servicio técnico + `roles`/`usuarios` + `secuencias_documento` + `notificaciones`.  
**Ausentes** (respecto a `solarfishdb`): `finca`, `componente_energetico`, `demanda_energetica`.

### 2.2 `solarfishdb` (solo referencia)

| Tabla / métrica | Valor aproximado |
|-----------------|------------------|
| Tablas | 36 (+3 solares) |
| `roles` | 2 (mismos nombres) |
| `usuarios` | 6 (3 con `id_rol=1` admin verificados activos) |
| `clientes` / `productos` / `ordenes_servicio` | 6 / 8 / 25 |
| `secuencias_documento` | 5 filas (contadores 2026) |
| Tablas solares | existen; **0 filas** |

Columnas de `usuarios`/`roles`: **compatibles** entre ambas bases (sin diferencias de tipo detectadas en columnas compartidas).

### 2.3 Proceso backend en el momento de la auditoría

En R5.1 el backend quedó en `:8080`. En R5.2 (2026-11-18) **el puerto 8080 no estaba en escucha**; los procesos `java` observados corresponden al language server del IDE, no al smoke. **No se reinició** el backend (restricción: no pruebas funcionales / no alterar el entorno operativo de esta fase). El análisis HTTP de consulta OT se basa en evidencia R5.1 + revisión de código.

---

## 3. Dependencias de autenticación

### 3.1 Modelo de seguridad (sin tabla de permisos)

No existe tabla `permisos` ni matriz rol–permiso. La autorización es:

1. JWT válido → `JwtAuthFilter` carga usuario + rol desde BD.
2. Autoridad Spring: `ROLE_` + `nombre_rol` (ej. `ROLE_ADMIN`).
3. `@PreAuthorize("hasRole('ADMIN')")` en controladores de módulo.
4. Rutas públicas en `SecurityConfig` (`/api/auth/**`, catálogo, consulta, imágenes).

### 3.2 Flujo de login (requisitos exactos)

`POST /api/auth/login` (`controllerUsuarioLogin` + `serviceUsuario.validarCredenciales`):

1. Usuario existe por `username` (`nombreUsuario`).
2. `password` plano coincide con `password_hash` vía **BCrypt**.
3. `email_verificado = true` → si no, **403** (“Debes verificar tu email…”).
4. Emite JWT con subject = username y claim `rol`.
5. Actualiza `ultimo_login` (única escritura del login).

`JwtAuthFilter` (peticiones posteriores):

- Token válido + usuario en BD con rol.
- `activo = true` y `nombre_rol` no vacío; si no, **no** publica autenticación → acaba en **401** en rutas protegidas.

### 3.3 Registro público vs admin API

| Mecanismo | Rol asignado | `email_verificado` | ¿Sirve para primer ADMIN? |
|-----------|--------------|--------------------|---------------------------|
| `POST /api/auth/registro` | **Hardcode `id_rol=2` (USUARIO)** | `false` (+ token 24h); si falla el correo, se marca `true` | **No** |
| `POST /api/usuarios` (`crearUsuarioAdmin`) | Cualquier `idRol` (incl. 1) | `true` inmediato | **No** (exige JWT ADMIN) |
| `POST /api/roles` | N/A | N/A | Exige ADMIN |

### 3.4 Registro mínimo para autenticar un administrador

**Tablas:** `roles` (ya OK) + `usuarios` (falta 1 fila).

| Columna `usuarios` | Obligatoria | Valor esperado para admin usable |
|--------------------|-------------|----------------------------------|
| `id_usuario` | PK AI | auto |
| `username` | UNIQUE NOT NULL | identificador de login |
| `password_hash` | NOT NULL | BCrypt (`$2a$…`) |
| `email` | UNIQUE NOT NULL | correo único |
| `id_rol` | FK → `roles.id_rol` NOT NULL | **1** (`ADMIN`) |
| `activo` | NOT NULL | `1` / true |
| `email_verificado` | NOT NULL default 0 | **1** / true |
| `fecha_creacion` | nullable | JPA `@PrePersist` si se crea por API |
| `token_verificacion*` | nullable | no necesarios si ya verificado |
| `foto_url` / `ultimo_login` | nullable | opcionales |

**Restricciones:**

- FK `usuarios.id_rol` → `roles.id_rol`
- UNIQUE `username`, UNIQUE `email`, UNIQUE `roles.nombre_rol`
- Sin defaults DB para username/password/email/id_rol/activo

**Autoridades:** con `nombre_rol=ADMIN`, Spring expone `ROLE_ADMIN` → satisface todos los `@PreAuthorize("hasRole('ADMIN')")` inventariados (~20 controladores de negocio + usuarios/roles).

---

## 4. Datos semilla necesarios

### 4.1 Fuentes inspeccionadas (no ejecutadas)

| Fuente | Contenido relevante |
|--------|---------------------|
| `data.sql` | Solo roles 1=`ADMIN`, 2=`USUARIO` |
| `V1…V19` | DDL histórico + semilla de **categorías** en V1; inserts de migración/rescate; **no** hay usuario admin |
| Entidades JPA | Esperan tablas ERP ya presentes en CE |
| `SecuenciaDocumentoService` | Crea secuencia en el primer documento del año si no existe |

### 4.2 Clasificación

#### (1) Obligatorios para iniciar la aplicación

Ninguno adicional. R5.1 demostró arranque con `ddl-auto=none` y tablas vacías (salvo roles).

#### (2) Obligatorios para autenticación (pruebas funcionales admin)

| Dato | Estado CE | Acción futura (R5.3+) |
|------|-----------|------------------------|
| Rol `ADMIN` / `USUARIO` | Presente | Conservar |
| Usuario admin (`id_rol=1`, activo, email verificado, BCrypt) | **Ausente** | Crear de forma controlada |

#### (3) Obligatorios para operar módulos (después del login)

Dependen del módulo; no bloquean el login:

| Dato | Por qué |
|------|---------|
| `categorias_producto` | FK de `productos.categoria_id` |
| `clientes` | OT, ventas, equipos |
| `proveedores` (+ contactos) | Compras / CxP |
| `productos` | Inventario, ventas, compras |
| `secuencias_documento` | **Auto-creadas** al emitir el primer documento; no requieren semilla previa |

#### (4) Opcionales / demostración

- Catálogo demo, OT históricas, ventas/compras de `solarfishdb`.
- Categorías genéricas de V1 (`GENERAL`, `ELECTRONICA`, …) — útiles pero no bloquean auth.
- Datos solares — vacíos incluso en SF; irrelevantes para CE.

---

## 5. Relaciones y restricciones (auth + núcleo)

```
roles (id_rol PK, nombre_rol UNIQUE)
   ↑
   │ FK id_rol NOT NULL
usuarios (id_usuario PK, username UNIQUE, email UNIQUE, password_hash, activo, email_verificado, …)
```

Relaciones ERP típicas (lectura):

- `productos` → `categorias_producto`
- `ordenes_servicio` → `clientes`, `equipos`
- `equipos` → `clientes`
- `ventas` → `clientes`
- `compras` → `proveedores`
- `documentos_orden_servicio` → `ordenes_servicio` (+ cotización opcional)

Integridad: CE ya tiene las FK; está vacía, así que no hay huérfanos. Cualquier carga futura debe respetar orden padres→hijos y no reutilizar a ciegas IDs de `solarfishdb` sin el mismo grafo.

---

## 6. Entidades solares residuales

### 6.1 Inventario en código

| Capa | Artefactos | ¿Controller? | ¿Frontend CE? |
|------|------------|--------------|---------------|
| Model | `fincaModel`, `componenteEnergeticoModel`, `modelDemandaEnergetica` | No | No |
| Repo | `FincaRepository`, `ComponenteEnergeticoRepository`, `DemandaEnergeticaRepository` | — | — |
| Service | `FincaService`, `ComponenteEnergeticoService`, `DemandaEnergeticaService` | — | — |

Tablas mapeadas: `finca`, `componente_energetico`, `demanda_energetica` — **solo en `solarfishdb`**, con **0 filas**.

### 6.2 Uso en Computer & Electronic

No hay controladores ni referencias en el frontend CE. Son **residuos del dominio SOLVIX/solar**, no funcionalidad activa del ERP.

### 6.3 Riesgo de mantenerlas

| Riesgo | Severidad | Nota |
|--------|-----------|------|
| Arranque con `ddl-auto=none` | Bajo | R5.1 OK |
| Llamada accidental a esos services/repos | Alto (SQLException tabla inexistente) | Hoy sin endpoint expuesto |
| Reactivar `ddl-auto=update` | Alto | Podría **crear** tablas solares en CE |
| Confusión de dominio en el código | Medio | Deuda técnica, no bloquea auth |

**Recomendación (no implementar aquí):** diferir eliminación/aislamiento a una fase de limpieza de código autorizada; no crear esas tablas en CE.

---

## 7. Comparación con `solarfishdb`

| Aspecto | Reutilizable con cuidado | No copiar automáticamente |
|---------|--------------------------|---------------------------|
| Estructura tablas ERP compartidas | Sí (compatible) | — |
| Filas `roles` | Ya alineadas en CE | No necesario |
| Un usuario admin (hash BCrypt + flags) | Posible copia **selectiva** si se conoce la contraseña | Copia masiva de 6 usuarios (PII / cuentas personales de prueba) |
| Categorías / productos / clientes | Posible como demo tras revisión | Mezcla identidad CE con datos históricos SF |
| OT, ventas, compras, documentos | No recomendado al inicio | Historial, tokens QR, archivos, secuencias |
| `secuencias_documento` | No copiar contadores SF | Desalinearía numeración en CE limpia |
| Tablas solares | No | No existen en CE; vacías en SF |

**Riesgos de reutilizar SF:** filtración de correos/usuarios reales de prueba, inconsistencia de negocio, arrastre de estado operativo, dificultad para distinguir “datos CE limpios” vs “legado solarfish”.

---

## 8. Análisis de la discrepancia HTTP (consulta OT)

### 8.1 Hechos (R5.1)

| Observación | Valor |
|-------------|-------|
| Cliente (`curl`) | HTTP **401** body `{"error":"Unauthorized"}` |
| Log servidor | `ResponseStatusExceptionResolver` → **404** `"Orden no encontrada."` |
| Hibernate | `SELECT` sobre órdenes por token (lectura OK) |
| Contraste | `GET /api/auth/verificar-email?token=…` devolvió **404** de negocio con cuerpo JSON propio |

### 8.2 Cadena de código

1. Ruta pública: `GET /api/v1/consulta/**` → `permitAll` en `SecurityConfig`.
2. `ConsultaPublicaController.consultaOt` → `DocumentoOrdenServicioService.consultaOtPublica`.
3. Token inexistente → `buscarPorTokenConsulta` lanza `ResponseStatusException(NOT_FOUND, "Orden no encontrada.")`.
4. `GlobalExceptionHandler` **no** maneja `ResponseStatusException`.
5. `SecurityConfig` **no** incluye `/error` en `permitAll`.
6. El `authenticationEntryPoint` personalizado escribe exactamente `{"error":"Unauthorized"}` (coincide con el body del cliente).

### 8.3 Causa más probable

El endpoint **sí es público y se ejecuta** (log 404 + SQL). Tras la excepción 404, el manejo de error de Spring Boot despacha o reevalúa hacia un camino que exige autenticación (típ. `/error` sin `permitAll`), y el cliente termina viendo el **401** del entry point de Security.

No es un fallo de conexión MySQL ni de `ddl-auto`. Tampoco invalida el smoke de catálogo (200).

### 8.4 Contraste con respuestas 404 “limpias”

Cuando el controlador devuelve `ResponseEntity.status(404).body(...)` (verificar-email), no pasa por ese camino de excepción → el cliente ve 404 correcto.

### 8.5 Acción propuesta (solo para fase autorizada posterior)

Añadir `/error` a `permitAll` y/o mapear `ResponseStatusException` en el advice — **sin** cambiar la semántica de consulta. No implementado en R5.2.

---

## 9. Riesgos identificados

1. **Bloqueo de pruebas autenticadas** hasta existir un admin verificable.  
2. **Huevo y gallina** del bootstrap admin vía API.  
3. **Copia masiva desde `solarfishdb`** → PII, historial y secuencias contaminan CE.  
4. **Reactivar `sql.init.mode=always`** reejecuta `data.sql` (roles OK) pero no crea admin; combinarlo con `ddl-auto=update` es peligroso por entidades solares.  
5. **Entidades solares residuales** latentes si alguien llama esos servicios o cambia DDL auto.  
6. **Discrepancia 401/404** puede confundir pruebas públicas de consulta OT.  
7. **Correo SMTP** afecta el registro público (verificación); para admin bootstrap conviene `email_verificado=true` de origen.  
8. Proceso R5.1 en `:8080` **ya no estaba activo** al auditar R5.2 — re-arranque debe ser explícito y controlado.

---

## 10. Estrategia recomendada de preparación de datos

Orden sugerido (requiere autorización; **no ejecutado**):

### Paso A — Autenticación (mínimo viable)

1. Conservar roles actuales (no recrear).  
2. Crear **un** usuario administrador en `computer_electronic` con:
   - `id_rol = 1`
   - `activo = 1`
   - `email_verificado = 1`
   - `password_hash` BCrypt nuevo (preferible) **o** copia selectiva de **una** cuenta admin conocida de SF  
3. Preferir **SQL/one-shot controlado** o script de bootstrap auditado — no registro público + promoción informal sin registro.  
4. Verificar login y un endpoint `ADMIN` de solo lectura (ej. listar usuarios/roles) en R5.3.

### Paso B — Semilla operativa mínima (después del admin)

1. Categorías (semilla V1 o subset CE).  
2. 1 cliente / 1 proveedor de prueba si se van a probar OT/compras.  
3. Dejar que `SecuenciaDocumentoService` cree contadores al primer documento (**no** importar secuencias SF).

### Paso C — Excluir por ahora

- Dump completo de `solarfishdb`.  
- Tablas/entidades solares.  
- Cambio de `ddl-auto` / `sql.init.mode`.  
- PC2 / Cloudflare.

---

## 11. Plan propuesto para R5.3

| # | Actividad | Autorización requerida |
|---|-----------|------------------------|
| 1 | Elegir método de bootstrap admin (SQL controlado vs copia 1:1 selectiva vs endpoint temporal) | Sí |
| 2 | Ejecutar **solo** la creación del admin en `computer_electronic` | Sí (escritura mínima) |
| 3 | Re-arrancar backend con `ddl-auto=none` + `sql.init.mode=never` | Sí |
| 4 | Smoke autenticado: login + 1–2 GET admin + catálogo público | Sí |
| 5 | Confirmar integridad (conteos tablas/FK/roles; usuarios = 1) | Lectura |
| 6 | (Opcional) Corregir `/error` o handler de `ResponseStatusException` | Cambio de código |
| 7 | (Opcional) Semilla categorías/cliente demo | Sí |
| 8 | Documentar `FASE_R5_3_…` y detenerse | — |

**Criterio de éxito R5.3:** un administrador puede autenticarse contra `computer_electronic` sin alterar `solarfishdb` ni el esquema CE.

---

## 12. Criterio de finalización R5.2

Este informe permite decidir cómo preparar `computer_electronic` sin perder información, sin modificar accidentalmente la base histórica y sin introducir inconsistencias.

**Fin de FASE R5.2 — esperando autorización explícita antes de implementar cualquier recomendación.**
