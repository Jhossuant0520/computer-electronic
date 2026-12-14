# FASE R5.1 — Smoke test controlado contra `computer_electronic`

**Fecha:** 2026-11-17  
**Alcance:** computador 1 (desarrollo)  
**Base objetivo:** `computer_electronic`  
**Base histórica (sin tocar):** `solarfishdb`  
**Estado:** arranque OK · integridad de esquema/datos conservada · API responde · **sin pruebas funcionales autorizadas**

---

## 1. Inicialización SQL revisada

| Artefacto | Ubicación | ¿Se ejecutó en R5.1? |
|-----------|-----------|----------------------|
| `data.sql` | `src/main/resources/data.sql` | **No** (`spring.sql.init.mode=never`) |
| `schema.sql` | no existe | — |
| Flyway/Liquibase | no hay dependencia en `pom.xml` | No |
| Scripts `db/migration/V1…V19` | recursos manuales | No (no hay runner automático) |

Contenido de `data.sql` (referencia; **no ejecutado** en este smoke):

- `INSERT` de roles `ADMIN` (id 1) y `USUARIO` (id 2) con `ON DUPLICATE KEY UPDATE`.

Mecanismos adicionales:

- `application.properties` (default) tiene `spring.sql.init.mode=always` y `spring.jpa.hibernate.ddl-auto=update` → **neutralizados** por override local.
- `spring.jpa.defer-datasource-initialization=true` permanece en default, irrelevante con `sql.init.mode=never`.
- Import local: `spring.config.import=optional:file:./application-local.properties` (archivo en la **raíz del backend**, gitignored).

---

## 2. Override local temporal

Archivo: `computerElectronicBackend/application-local.properties` (gitignored; **no versionado**).

Propiedades efectivas para R5.1 (secretos omitidos):

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/computer_electronic
spring.jpa.hibernate.ddl-auto=none
spring.sql.init.mode=never
# mail username/password locales existentes — no documentados
```

Credenciales JDBC: siguen el default de `application.properties` (`DB_USERNAME` / `DB_PASSWORD` o fallback local).  
**No** se modificó `application.properties`, `application-prod.properties` ni Cloudflare.

---

## 3. Verificación previa

| Chequeo | Resultado |
|---------|-----------|
| Base seleccionada | `computer_electronic` (URL en `application-local.properties`) |
| Perfil Spring | `default` (log: *No active profile set*) |
| MySQL/MariaDB | escuchando; cliente `mysql.exe` OK (MariaDB 10.4.32) |
| Hibernate | `ddl-auto=none` vía local override |
| Init SQL automático | `spring.sql.init.mode=never` |
| Puerto 8080 previo | libre |

### Snapshot **ANTES**

| Métrica | `computer_electronic` |
|---------|------------------------|
| Tablas (BASE TABLE) | **33** |
| Foreign keys | **40** |
| `usuarios` | **0** |
| `roles` | **2** (`ADMIN`, `USUARIO`) |

Nota respecto a R5: en la auditoría R5 `roles` figuraba en 0. Al inicio de R5.1 ya había 2 filas compatibles con `data.sql`. **Este smoke no las insertó** (`sql.init.mode=never`; conteo estable antes/después). `solarfishdb` no se modificó.

---

## 4. Primer arranque

**Comando:** `mvn -q spring-boot:run` desde `computerElectronicBackend`  
**Log:** `computerElectronicBackend/logs/r5_1_smoke_startup.log` (local; no versionar secretos)

| Evento | Evidencia |
|--------|-----------|
| Contexto Spring | `Starting ProjectRegisterComputerBackendApplication` · Java 21.0.5 · PID 5576 |
| Perfil | `default` |
| HikariCP | `HikariPool-1 - Start completed` |
| Hibernate | ORM 6.6.53; sin mensajes de creación/alteración de esquema |
| Security | cadena cargada; sin fallo de arranque |
| Controllers/servicios | contexto completo |
| Puerto | **Tomcat started on port 8080** · context `/` |
| Resultado | **Started … in 28.895 seconds** |

Advertencias no bloqueantes:

- Deprecación `MySQL8Dialect`
- `spring.jpa.open-in-view` habilitado por defecto

Entidades solares residuales (`finca`, `componente_energetico`, `demanda_energetica`) **no** provocaron fallo de arranque con `ddl-auto=none` (no hay validación/creación de esquema).

**Estado al cierre de R5.1:** proceso de backend **sigue en ejecución** en `:8080` (PID JVM 5576).

---

## 5. Smoke tests (solo lectura / sin mutación de datos)

No hay Actuator (`/actuator/health` no aplica / no expuesto como health público).

| Prueba | Método / ruta | Resultado | Notas |
|--------|---------------|-----------|-------|
| Catálogo productos | `GET /api/v1/catalogo/productos` | **200** `[]` | Público; BD vacía de productos |
| Catálogo categorías | `GET /api/v1/catalogo/categorias` | **200** `[]` | Público |
| Verificación email (token fake) | `GET /api/auth/verificar-email?token=smoke` | **404** `Token inválido o expirado` | Público; sin escritura |
| Usuarios (protegido) | `GET /api/usuarios` | **401** `{"error":"Unauthorized"}` | Esperado sin JWT |
| Health Actuator | `GET /actuator/health` | no usable / 401 | Sin endpoint de salud dedicado |
| Consulta OT token fake | `GET /api/v1/consulta/ot/smoke-r51-nonexistent` | cliente: **401**; log servidor: **404** *Orden no encontrada* + `SELECT` Hibernate | Endpoint alcanzado; discrepancia HTTP vs resolver a diagnosticar en fase posterior (sin cambios estructurales aquí) |

**No** se realizó login exitoso ni se usaron credenciales reales.  
No se ejecutaron `INSERT` / `UPDATE` / `DELETE` / `DROP` / `TRUNCATE` / migraciones desde esta fase.

Errores SQL en log de arranque/smoke: **ninguno** (`SQLException` / `SQLGrammarException` / ejecución de `data.sql`: ausentes).

---

## 6. Integridad de la base (antes vs después)

| Métrica | Antes | Después | Δ |
|---------|-------|---------|---|
| Tablas | 33 | 33 | 0 |
| FK | 40 | 40 | 0 |
| `usuarios` | 0 | 0 | 0 |
| `roles` | 2 | 2 | 0 |

`solarfishdb` (control): sigue con datos históricos (p. ej. ~36 tablas / usuarios existentes); **no** fue objetivo del arranque.

**Conclusión de integridad:** la base `computer_electronic` **no sufrió modificaciones** de estructura ni de datos durante R5.1.

---

## 7. Conclusión y límites

| Ítem | Estado |
|------|--------|
| Backend inicia contra `computer_electronic` | **OK** |
| `ddl-auto=none` + `sql.init.mode=never` | **OK** |
| API responde en `:8080` | **OK** |
| Esquema/datos intactos | **OK** |
| Usuarios operativos | **0** — login real no viable aún |
| Entidades solares sin tabla | Arranque tolerado; riesgo en uso futuro de esos repositorios |
| Pruebas funcionales / carga de datos / PC2 / Cloudflare | **Pendientes — requieren autorización** |

---

## 8. Próximos pasos (requieren autorización explícita)

1. Detener o mantener el proceso local según necesidad.
2. Definir estrategia de datos semilla (usuarios/roles) **sin** `ddl-auto=update` ciego.
3. Decidir tratamiento de entidades solares residuales.
4. Recién entonces: pruebas funcionales autenticadas.

**Fin de FASE R5.1 — esperando autorización antes de continuar.**
