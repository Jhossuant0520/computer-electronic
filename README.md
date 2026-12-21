# Computer & Electronic

Sistema de gestión operativa para **Computer & Electronic Center S.A.S.**: acceso, inventario, comercial, servicio técnico, reportes y documentos.

Este monorepo agrupa el backend API, el panel web Angular y el asistente de escritorio que inicializa el primer administrador. La base de datos de trabajo es **`computer_electronic`**. No usar `solarfishdb`.

## Arquitectura

```text
Computer&Electronic/
├── computerElectronicBackend/          # API Spring Boot (Java 21)
├── computerElectronicFrontend/         # Panel Angular
├── computerElectronicBootstrapDesktop/ # Asistente Swing → perfil bootstrap
├── design-system/                      # Constitución de diseño multi-marca
└── README.md
```

| Módulo | Responsabilidad |
|--------|-----------------|
| **Backend** | API REST, seguridad JWT, persistencia JPA/MariaDB-MySQL, PDF, correo, perfil `bootstrap` del primer ADMIN. |
| **Frontend** | Interfaz operativa (catálogo, comercial, servicio técnico, análisis, cuenta). Consume la API. |
| **Bootstrap Desktop** | UI local Swing. Lanza el JAR del backend con `ProcessBuilder` y perfil `bootstrap`. No abre MariaDB por sí mismo. |

### Relación entre módulos

1. **Frontend ↔ Backend:** el panel llama a la API (desarrollo típico: `http://localhost:4200` → backend local; CORS configurado en el backend).
2. **Desktop → Backend:** el asistente construye un proceso hijo (`java -jar … --spring.profiles.active=bootstrap`), pasa credenciales de ADMIN solo por entorno temporal, y aplica una lista blanca de variables. El hijo aplica `BootstrapDatasourceGuard` (schema real igual a `app.bootstrap.expected-schema` del archivo local; sin la propiedad, solo `computer_electronic`).
3. **Desktop ↛ Frontend:** no hay dependencia de compilación ni runtime entre Desktop y Angular.

## Tecnologías y requisitos

| Área | Stack |
|------|--------|
| Backend | Java **21**, Spring Boot **3.5.x**, Maven, JPA/Hibernate, JWT |
| Frontend | Angular **20**, Node.js / npm, TypeScript |
| Desktop | Java **21**, Swing, Maven |
| Datos | MariaDB/MySQL — schema **`computer_electronic`** |

Requisitos locales habituales: JDK 21, Maven 3.9+, Node.js LTS (para el frontend), instancia MariaDB/MySQL con la base `computer_electronic` creada (esquema gestionado fuera de Hibernate `ddl-auto=none`).

## Compilación rápida

### Backend

```powershell
Set-Location -LiteralPath "…\Computer&Electronic\computerElectronicBackend"
mvn test
mvn -DskipTests package
```

Configuración local: copiar `.env.example` y/o `application-local.properties.example` (ambos gitignored en sus versiones reales). Preferir `CE_CONFIG_FILE` con ruta absoluta al `application-local.properties`. Detalle: [`computerElectronicBackend/README.md`](computerElectronicBackend/README.md).

### Frontend

En PowerShell, la ruta con `&` puede romper `npm.ps1`. Preferir invocación directa de `ng`:

```powershell
Set-Location -LiteralPath "…\Computer&Electronic\computerElectronicFrontend"
node .\node_modules\@angular\cli\bin\ng.js test --watch=false --browsers=ChromeHeadless
node .\node_modules\@angular\cli\bin\ng.js build
```

### Bootstrap Desktop

```powershell
Set-Location -LiteralPath "…\Computer&Electronic\computerElectronicBootstrapDesktop"
mvn test package
```

Distribución portable y uso del botón **Inicializar sistema**: ver [`computerElectronicBootstrapDesktop/README.md`](computerElectronicBootstrapDesktop/README.md).

## Perfil bootstrap (precauciones)

- Solo para crear el **primer ADMIN** en la base de la instalación (`computer_electronic` en la instalación actual).
- No usar en arranque normal, tests habituales ni producción web.
- `ddl-auto=none`, `sql.init=never`, sin servidor HTTP (`web-application-type=none`).
- El Guard compara el schema real con `app.bootstrap.expected-schema` (en el `application-local.properties`). Ausente (transición): solo `computer_electronic`. Rechaza siempre `solarfishdb` y los schemas de sistema. Detalle: [`computerElectronicBackend/README.md`](computerElectronicBackend/README.md).
- Credenciales: variables temporales `BOOTSTRAP_ADMIN_*` o consola; nunca versionar contraseñas ni pasarlas por argumentos CLI.
- Códigos de salida del proceso: `0` CREATED, `2` SKIPPED, `1` FAILED.

## Qué no versionar

`target/`, `node_modules/`, `dist/`, `.angular/`, logs, `.env`, `application-local.properties`, `*.bak`, backups, dumps SQL y salidas `*-out.txt` de build/prueba. Ver [`.gitignore`](.gitignore).

## Documentación adicional

- Backend: `computerElectronicBackend/README.md` y `computerElectronicBackend/docs/backend/historico/`
- Frontend / auditorías: `computerElectronicFrontend/docs/auditorias/`
- Desktop: `computerElectronicBootstrapDesktop/docs/`
- Diseño: `design-system/DESIGN_CONSTITUTION.md`
