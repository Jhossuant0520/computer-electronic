# Flyway — Computer & Electronic

Las migraciones de esquema se aplican con un comando Maven explícito. Spring Boot no las ejecuta al arrancar.

Motor de referencia: MariaDB 10.4.32. Charset `utf8mb4`. Collation canónica `utf8mb4_general_ci`.

## Arquitectura

Flyway vive solo en el perfil Maven `db-migrate` (`flyway-maven-plugin`). No es dependencia del backend: no está en el classpath de la aplicación y no hay `spring-boot-starter-flyway`.

El arranque normal conserva:

- `spring.jpa.hibernate.ddl-auto=none`
- `spring.sql.init.mode=never`
- `spring.flyway.enabled=false`

`spring.flyway.enabled=false` es un seguro. Aunque alguien agregue Flyway al runtime más adelante, la aplicación no migrará sola.

## Ubicación y nombres

Única ubicación que el plugin escanea:

`classpath:db/flyway`

Archivos:

`src/main/resources/db/flyway/`

| Archivo | Qué hace |
|---|---|
| `V1__baseline_computer_electronic.sql` | Crea las 33 tablas, claves, índices y ENUM del esquema oficial. Sin datos. |
| `V2__seed_required_roles.sql` | Inserta los roles `ADMIN` (id 1) y `USUARIO` (id 2). |
| `V3__…` y siguientes | Cada cambio posterior de esquema o de catálogo obligatorio. Un archivo nuevo. Nunca se edita uno ya aplicado. |

El separador del nombre es doble guion bajo: `V{versión}__{descripcion}.sql`.

`V1` sale del candidato estructural validado en la fase F2. No recrea el historial manual `V1`–`V19`.

`V2` no crea usuarios. El primer administrador lo crea el perfil `bootstrap`, y solo si el rol `ADMIN` ya existe. El registro público asigna el rol con `findById(2)`; por eso el id de `USUARIO` es fijo.

## Por qué el backend no migra al arrancar

El goal de Flyway no está enganchado a `compile`, `test` ni `package`. Sin `-Pdb-migrate`, Maven ni siquiera carga el plugin. Spring no ve las clases de Flyway, así que su auto-configuración no arranca.

## Scripts históricos `db/migration`

`src/main/resources/db/migration/` conserva los 19 scripts manuales (`V1__fase1_gestion_comercial.sql` … `V19__cuentas_por_pagar.sql`).

No se borran, no se editan y no se ejecutan. Flyway no los escanea: su ubicación es `classpath:db/flyway`, no `classpath:db/migration`. Los números `V1` y `V2` de esa carpeta histórica no forman parte de la cadena Flyway.

## Variables de entorno

El comando no lleva una base fija. La URL, el usuario y la contraseña salen solo del entorno. No van en `pom.xml`, `application.properties`, `application-local.properties`, SQL ni en este documento.

| Variable | Contenido |
|---|---|
| `CE_FLYWAY_URL` | JDBC completo, incluido host, puerto y nombre de base. Ejemplo de forma: `jdbc:mariadb://HOST:PUERTO/NOMBRE_BASE` |
| `CE_FLYWAY_USER` | Usuario con permiso para crear tablas en esa base. |
| `CE_FLYWAY_PASSWORD` | Contraseña de ese usuario. |

Son distintas de `DB_URL`, `DB_USERNAME` y `DB_PASSWORD`, que usa el arranque de Spring. Así se puede migrar un destino sin cambiar la base con la que arranca la aplicación.

PowerShell:

```powershell
$env:CE_FLYWAY_URL = "jdbc:mariadb://HOST:PUERTO/NOMBRE_BASE"
$env:CE_FLYWAY_USER = "usuario"
$env:CE_FLYWAY_PASSWORD = "contraseña"
```

La base debe existir antes del comando, vacía en una instalación nueva, con:

```sql
CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci
```

Flyway tiene `createSchemas=false`: no crea la base si el nombre está mal.

El plugin usa `org.mariadb.jdbc:mariadb-java-client`, aislado en el perfil. No entra al classpath de Spring Boot. La URL de migración es `jdbc:mariadb://…`.

`mysql-connector-j` 9.x permanece en el runtime del backend. Contra MariaDB 10.4 esa combinación conecta, pero el driver presenta el servidor como MySQL 5.5 y Flyway no reconoce el motor. Por eso el plugin no lo usa.

En Flyway 11, `flyway:validate` antes del primer `migrate` termina con error si V1 o V2 siguen pendientes (`Detected resolved migration not applied`). No indica que el SQL esté mal. La validación que confirma checksums es la que se ejecuta después de aplicar.

## Comandos

Desde `computerElectronicBackend`. Hace falta `process-resources` porque la ubicación es `classpath:db/flyway` y el goal directo no copia `src/main/resources` a `target/classes`. Sin ese paso, Flyway no ve los scripts o usa una copia vieja.

Aplicar migraciones pendientes:

```text
mvn -Pdb-migrate process-resources flyway:migrate
```

Ver el estado sin aplicar cambios (`Pending` / `Success`):

```text
mvn -Pdb-migrate process-resources flyway:info
```

Comprobar checksums de lo ya aplicado, sin ejecutar migraciones pendientes:

```text
mvn -Pdb-migrate process-resources flyway:validate
```

`info` y `validate` abren una conexión JDBC. No ejecutan `V1` ni `V2`.

Configuración fija del perfil:

- `baselineOnMigrate=false`
- `validateOnMigrate=true`
- `cleanDisabled=true` (`flyway:clean` queda rechazado)
- `outOfOrder=false`
- ubicación exclusiva `classpath:db/flyway`

## Instalación nueva

1. Crear una base vacía con `utf8mb4` / `utf8mb4_general_ci`.
2. Exportar `CE_FLYWAY_URL`, `CE_FLYWAY_USER` y `CE_FLYWAY_PASSWORD` hacia esa base.
3. Ejecutar `mvn -Pdb-migrate process-resources flyway:migrate`.
4. Confirmar con `flyway:info` que `V1` y `V2` quedaron en Success.
5. Arrancar el backend con `ddl-auto=none`. Si hace falta el primer administrador, usar el perfil `bootstrap` en un paso aparte. Flyway no lo crea.

`baselineOnMigrate` permanece en false: una instalación nueva no debe marcar el esquema como ya migrado sin ejecutar `V1`.

## Instalación que ya tiene datos

No aplicar este baseline sobre una base que ya tiene las 33 tablas. `V1` haría `CREATE TABLE` y fallaría; `V2` chocaría con los roles existentes.

Adoptar Flyway en una instalación ya operativa es una decisión posterior. Exige respaldo previo y un procedimiento propio (por ejemplo, registrar la línea base sin reejecutar `V1`/`V2`). Este documento no habilita `baselineOnMigrate`.

Antes de cualquier `migrate` contra una base que no esté vacía:

1. Detener escrituras si la operación lo permite.
2. Sacar un volcado completo (estructura y datos) y guardarlo fuera del repositorio.
3. Comprobar que `CE_FLYWAY_URL` apunta al destino previsto y no a otra base.
4. Ejecutar `flyway:info` antes de `flyway:migrate`.

## Migraciones ya aplicadas

No se editan. Flyway guarda el checksum; un cambio en un archivo aplicado hace fallar `validate` y `migrate`.

El cambio siguiente es un archivo nuevo con la próxima versión (`V3__…`). Si un archivo aplicado quedó mal, se corrige con una migración nueva, no reescribiendo la historia.

## Qué no hace este mecanismo

- No arranca Spring Boot.
- No ejecuta el bootstrap del primer ADMIN.
- No lee ni escribe `application-local.properties`.
- No toca los scripts históricos `db/migration`.
- No incluye una base de datos fija en el comando.
