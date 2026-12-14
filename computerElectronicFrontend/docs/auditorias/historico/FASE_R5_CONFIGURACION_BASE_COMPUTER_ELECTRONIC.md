# FASE R5 — Configuración de base de datos Computer & Electronic

**Fecha:** 2026-11-17  
**Alcance:** computador 1 (desarrollo)  
**Base objetivo:** `computer_electronic`  
**Base histórica (conservar):** `solarfishdb`  
**Estado:** auditoría + override local preparado; **backend no iniciado**; **sin migraciones**

---

## 1. Configuración actual (qué usa el backend en desarrollo)

| Fuente | Rol | DB efectiva (antes de R5) |
|--------|-----|---------------------------|
| `application.properties` (default) | Perfil local | `jdbc:mysql://localhost:3306/solarfishdb` vía `${DB_URL:…}` |
| Usuario default | `${DB_USERNAME:root}` | root |
| Password | `${DB_PASSWORD:…}` | fallback local (no se documenta el valor) |
| `application-local.properties` | Import opcional gitignored | Antes: **solo mail**; **no** override de DB |
| `.env` | No presente en PC1 | — |
| Env `DB_*` / `SPRING_PROFILES_ACTIVE` | unset en proceso/usuario/máquina | — |
| `application-prod.properties` | Solo con `prod` | `DB_URL` obligatorio; `ddl-auto=none` |
| `application-test.properties` | Tests | H2 in-memory (no MySQL) |

**Conclusión de arranque local (pre-cambio):** sin `DB_URL` ni URL en local → apunta a **`solarfishdb`**.

### JPA / SQL init (perfil default)

| Propiedad | Valor |
|-----------|--------|
| `spring.jpa.hibernate.ddl-auto` | `update` |
| `spring.jpa.defer-datasource-initialization` | `true` |
| `spring.sql.init.mode` | `always` |
| Dialect | MySQL8 |

### Flyway

- **No** hay dependencia Flyway en `pom.xml`.
- Existen scripts manuales `src/main/resources/db/migration/V1…V19`.
- Prod documenta esquema gestionado fuera de la app (`ddl-auto=none`).
- No hay tablas `flyway_schema_history` en ninguna de las dos bases.

---

## 2. Verificación de `computer_electronic`

| Chequeo | Resultado |
|---------|-----------|
| Existe | **Sí** |
| Acceso MySQL local | **Sí** (cliente Server 8.0; sin exponer credenciales) |
| Tablas BASE | **33** |
| Vistas | 0 |
| Procedimientos/funciones | 0 |
| FK | **40** |
| Índices (nombres distintos) | **65** |
| Historial Flyway | No aplica / no existe |

### Tablas en `computer_electronic`

`ajustes_costo_producto`, `categorias_producto`, `clientes`, `compras`, `contactos_proveedor`, `cotizaciones_comerciales`, `cotizaciones_servicio`, `cuentas_por_pagar`, `detalles_cotizacion_comercial`, `detalles_cotizacion_servicio`, `detalle_compra`, `detalle_devolucion_compra`, `detalle_devolucion_venta`, `detalle_venta`, `devoluciones_compra`, `devoluciones_venta`, `documentos_cotizacion_comercial`, `documentos_orden_servicio`, `entregas_orden_servicio`, `equipos`, `historial_estado_orden_servicio`, `movimientos_inventario`, `notificaciones`, `ordenes_servicio`, `orden_servicio_repuestos`, `pagos_cxp`, `productos`, `proveedores`, `recepciones_orden_servicio`, `roles`, `secuencias_documento`, `usuarios`, `ventas`.

### Datos (conteos exactos, muestra)

| Tabla | `computer_electronic` | `solarfishdb` |
|-------|----------------------|---------------|
| usuarios | **0** | 6 |
| roles | 2 | 2 |
| clientes | **0** | 6 |
| productos | **0** | 8 |
| ventas | **0** | 6 |
| ordenes_servicio | **0** | 25 |
| compras | **0** | 2 |

**Hallazgo crítico:** la nueva base tiene **estructura ERP alineada**, pero **casi sin datos de negocio** (solo roles). No está “sincronizada” en contenido con la histórica.

---

## 3. Compatibilidad con el backend

### Comparación de esquema `computer_electronic` vs `solarfishdb`

| Aspecto | Resultado |
|---------|-----------|
| Tablas ERP compartidas (33) | Mismos nombres |
| Nº columnas por tabla compartida | **Idéntico** |
| Diff nombre/tipo de columna (compartidas) | **Ninguno** |
| Tablas solo en histórica | `finca`, `componente_energetico`, `demanda_energetica` (+2 FK entre ellas) |
| Índices/FK | CE 65/40 · OLD 67/42 (delta = legado solar) |

### Entidades JPA vs `computer_electronic`

| Entidad / tabla | En CE DB |
|------------------|----------|
| Núcleo ERP (usuarios, roles, clientes, productos, ventas, compras, CxP, OT, cotizaciones, notificaciones, etc.) | **Presente** |
| `finca` | **Ausente** |
| `componente_energetico` | **Ausente** |
| `demanda_energetica` | **Ausente** |

Esas tres entidades **siguen en el código** (`fincaModel`, `componenteEnergeticoModel`, `modelDemandaEnergetica`).

### Riesgo con `ddl-auto=update`

Al arrancar contra `computer_electronic`, Hibernate puede **crear** automáticamente `finca`, `componente_energetico` y `demanda_energetica`.  
Eso sería una **modificación de esquema** no autorizada en esta fase si se inicia el backend sin control.

### Migraciones V1–V19

Scripts manuales presentes; **no ejecutados** en R5. No hay evidencia de tabla de historial Flyway. El esquema CE ya refleja el ERP (tablas V1–V19 relevantes presentes por duplicación estructural).

### Conclusión de compatibilidad estructural

**Compatible para el ERP Computer & Electronic** a nivel de tablas/columnas compartidas.  
**No equivalente en datos.**  
**Pendiente decisión** sobre entidades solares residuales + política `ddl-auto` antes del primer arranque.

---

## 4. Cambio local preparado (PC1)

### Hecho (gitignored)

Archivo: `computerElectronicBackend/application-local.properties`  
Backup: `application-local.properties.bak-pre-R5`

Añadido (sin password en claro nuevo):

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/computer_electronic
```

Credenciales: siguen heredando `DB_USERNAME` / `DB_PASSWORD` o defaults de `application.properties`.  
Mail local existente: conservado (no versionado).

### Ejemplos versionados (documentación)

- `application-local.properties.example` — URL de ejemplo → `computer_electronic` (histórica comentada).
- `.env.example` — `DB_URL` → `computer_electronic`.

**No** se modificó `application-prod.properties`.  
**No** se eliminó ni alteró `solarfishdb`.

---

## 5. Restricciones respetadas

- Sin DROP / TRUNCATE / DELETE de datos
- Sin migraciones ejecutadas
- Sin cambios de estructura SQL
- Sin Cloudflare / PC2
- Sin arranque del backend en esta fase
- Sin publicar secretos ni passwords en el informe / Git

---

## 6. Cambios propuestos / siguientes pasos (requieren autorización)

1. **Autorizar arranque** del backend en PC1 contra `computer_electronic`.
2. Antes o al arrancar, decidir:
   - **A)** Dejar `ddl-auto=update` (puede crear tablas solares faltantes), o  
   - **B)** Override local temporal `spring.jpa.hibernate.ddl-auto=validate` / `none` para smoke sin alterar esquema, o  
   - **C)** Retirar/aislar entidades solares en una fase posterior.
3. **Datos:** si se necesita continuidad operativa, planificar **copia de datos** desde `solarfishdb` → `computer_electronic` (fuera de R5; con backup).
4. Pruebas de conexión / login / módulos solo tras autorización.
5. No tocar PC2 hasta validar PC1.

---

## 7. Veredicto R5

| Ítem | Estado |
|------|--------|
| Override local → `computer_electronic` | **Preparado** |
| Estructura ERP | **Compatible** |
| Datos | **Incompletos / vacíos** vs histórica |
| Listo para iniciar backend | **Pendiente autorización** (+ decisión ddl-auto / entidades solares) |

**Detenido.** Esperando autorización para iniciar el backend y pruebas de conexión.
