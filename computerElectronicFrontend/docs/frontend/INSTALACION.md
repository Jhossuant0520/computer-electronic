# Instalación del frontend por `config.json`

Cada copia publicada de Computer & Electronic lee `/config/config.json` al arrancar. El mismo build sirve para varias instalaciones: se reemplaza ese archivo y se recarga el navegador. No hace falta volver a compilar Angular.

`features.showPublicCatalog` forma parte del contrato y se conserva en el archivo. Hoy no cambia ninguna pantalla.

## 1. Requisitos del frontend

- Node.js y npm compatibles con Angular 20.
- El artefacto ya compilado, o el código de `computerElectronicFrontend` para generarlo.
- Un `config.json` válido, contrato `1.0`, sin contraseñas, tokens ni claves.
- El backend ya disponible en las URLs que se van a declarar. Este frontend no crea bases de datos ni modifica el servidor.

## 2. Ejecución del build

Desde `computerElectronicFrontend`:

```bash
npm install
npx ng build
```

El resultado queda en:

```text
dist/computerElectronicFrontend/browser/
```

Ese directorio es la carpeta que se publica. El resto del repositorio no se copia al servidor web.

## 3. Ubicación de `config.json` en el artefacto

```text
dist/computerElectronicFrontend/browser/config/config.json
```

El navegador lo pide en `/config/config.json`. Angular copia `public/` al build, así que el ejemplo del repositorio viaja dentro del artefacto.

## 4. Cómo reemplazar el archivo después del build

1. Conserva `dist/computerElectronicFrontend/browser/` tal como salió del build.
2. Sustituye únicamente `config/config.json` dentro de esa carpeta publicada.
3. No reemplaces `index.html`, los `.js` ni los `.css`.
4. Recarga el sitio. La identidad, las URLs y el contacto salen del archivo nuevo.

También se puede editar el JSON en el servidor después de copiar la carpeta. El efecto es el mismo.

## 5. Cómo configurar una instalación nueva

Copia el ejemplo y cambia los valores de esa instalación. `schemaVersion` se queda en `"1.0"`.

Instalación de ejemplo, Computer & Electronic (datos de demostración ya usados en el ejemplo del repositorio):

```json
{
  "schemaVersion": "1.0",
  "installation": { "environment": "test" },
  "branding": {
    "displayName": "Computer & Electronic",
    "shortName": "C&E",
    "logoUrl": "/LogoEmpresa1.png",
    "faviconUrl": "/logoCompuu.ico",
    "colors": { "primary": "#4fd1ff", "secondary": "#38bdf8", "accent": "#00e5ff" },
    "typography": { "fontFamily": "Inter, Geist, sans-serif" }
  },
  "contact": {
    "phone": "+57 302 5499616",
    "whatsapp": "+57 317 290 1206",
    "email": "soporte@computerelectronic.com",
    "address": "B.Gaitan Calle 50 #53-04",
    "website": "https://test.computerelectroniccentersas.com/"
  },
  "urls": {
    "apiOrigin": "https://api-test.computerelectroniccentersas.com",
    "apiBaseUrl": "https://api-test.computerelectroniccentersas.com/api",
    "publicWebBaseUrl": "https://test.computerelectroniccentersas.com"
  },
  "features": { "showPublicCatalog": true }
}
```

Instalación ficticia distinta. Sirve para comprobar que el mismo build cambia de identidad al sustituir el archivo:

```json
{
  "schemaVersion": "1.0",
  "installation": { "environment": "demo" },
  "branding": {
    "displayName": "Taller Demostración Andina",
    "shortName": "TDA",
    "logoUrl": "/marca-demostracion.png",
    "faviconUrl": "/favicon-demostracion.ico",
    "colors": { "primary": "#c45c26", "secondary": "#8c3d12", "accent": "#e8a317" },
    "typography": { "fontFamily": "Georgia, serif" }
  },
  "contact": {
    "phone": "+57 601 555 0101",
    "whatsapp": "+57 320 555 0199",
    "email": "hola@taller-demostracion.example",
    "address": "Carrera 7 #12-34, Local 2, Bogotá",
    "website": "https://taller-demostracion.example"
  },
  "urls": {
    "apiOrigin": "https://api.taller-demostracion.example",
    "apiBaseUrl": "https://api.taller-demostracion.example/api",
    "publicWebBaseUrl": "https://taller-demostracion.example"
  },
  "features": { "showPublicCatalog": false }
}
```

El logotipo y el favicon son rutas públicas (`/archivo.png`) o URLs `http(s)`. Si el archivo no está en la carpeta publicada, el navegador no podrá mostrarlo. Un logo que no carga vuelve una sola vez a `/LogoEmpresa1.png`.

## 6. Cómo configurar las URLs del backend

| Campo | Uso |
|---|---|
| `urls.apiOrigin` | Host del backend, sin `/api`. Sirve para fotos y archivos relativos. |
| `urls.apiBaseUrl` | Prefijo REST, con `/api`. Los servicios arman `{apiBaseUrl}/v1/...`. |
| `urls.publicWebBaseUrl` | Sitio público de esta instalación (consultas y enlaces al cliente). |

Las tres son obligatorias y deben ser `http://` o `https://`. No llevan barra al final: si el archivo la trae, el arranque la quita para no duplicarla al concatenar.

Ejemplo correcto después de la normalización:

```text
https://api.taller-demostracion.example/api/v1/productos
```

Ejemplo que el arranque evita:

```text
https://api.taller-demostracion.example/api//v1/productos
```

## 7. Cómo configurar el branding

| Campo | Uso |
|---|---|
| `branding.displayName` | Nombre comercial. Título del navegador y textos de marca. |
| `branding.shortName` | Nombre corto. |
| `branding.logoUrl` | Logotipo. |
| `branding.faviconUrl` | Icono de la pestaña. Reemplaza el `link rel="icon"` existente. |
| `branding.colors.primary` | Color principal, hexadecimal. |
| `branding.colors.secondary` | Color secundario, hexadecimal. |
| `branding.colors.accent` | Acento, hexadecimal. |
| `branding.typography.fontFamily` | Familia CSS ya disponible en el equipo, por ejemplo `Inter, sans-serif`. |

No pongas una URL dentro de `fontFamily` (`url(`, `http://`, `https://`). El tema claro/oscuro sigue en `ce-theme`. Este archivo no lo cambia.

## 8. Cómo configurar el contacto

| Campo | Enlace |
|---|---|
| `contact.phone` | `tel:` |
| `contact.whatsapp` | `https://wa.me/` con los dígitos del número, sin agregar otro indicativo. |
| `contact.email` | `mailto:` |
| `contact.address` | Texto. No abre un mapa. |
| `contact.website` | Enlace `http(s)` si el campo tiene valor. |

Un campo vacío oculta su enlace. No se rellena con el contacto de otra instalación.

Estos datos son los de la empresa. Teléfonos de clientes, visitantes y proveedores siguen siendo los de cada registro.

## 9. Campos obligatorios

Tienen que existir y, salvo el contacto, no pueden ir vacíos:

- `schemaVersion`: exactamente `"1.0"`.
- `installation.environment`: texto no vacío. Solo identifica el entorno; no elige archivos de Angular.
- `branding.displayName`, `shortName`, `logoUrl`, `faviconUrl`.
- `branding.colors.primary`, `secondary`, `accent`: `#RGB`, `#RRGGBB` o `#RRGGBBAA`.
- `branding.typography.fontFamily`.
- `contact.phone`, `whatsapp`, `email`, `address`, `website`: deben existir como texto. Pueden ser `""`.
- Si `website` no está vacío, debe ser `http://` o `https://`.
- `urls.apiOrigin`, `apiBaseUrl`, `publicWebBaseUrl`.
- `features.showPublicCatalog`: `true` o `false`.

Cualquier otra clave se rechaza. También se rechazan claves de secreto (`password`, `token`, `jwt`, `apikey`, `credential` y equivalentes).

## 10. Si falta o es inválido el JSON

En un build de producción (`environment.production === true`):

- La aplicación no arranca.
- No aplica URLs, branding ni contacto a medias.
- Muestra el aviso de configuración y el campo que falló.

En desarrollo (`ng serve`, pruebas):

- Si el archivo falta o no valida, la app sigue con las URLs y la identidad compiladas en `environment`.
- Si `public/config/config.json` existe y es válido, ese archivo manda, también en `ng serve`.

## 11. Desarrollo local

Para hablar con el backend de `http://localhost:8080`, el `config.json` de `public/config/` debe usar esas URLs o hay que quitar el archivo para activar el fallback.

Ejemplo local, sin secretos:

```json
{
  "schemaVersion": "1.0",
  "installation": { "environment": "development" },
  "branding": {
    "displayName": "Computer & Electronic",
    "shortName": "C&E",
    "logoUrl": "/LogoEmpresa1.png",
    "faviconUrl": "/logoCompuu.ico",
    "colors": { "primary": "#4fd1ff", "secondary": "#38bdf8", "accent": "#00e5ff" },
    "typography": { "fontFamily": "Inter, Geist, sans-serif" }
  },
  "contact": {
    "phone": "",
    "whatsapp": "",
    "email": "",
    "address": "",
    "website": ""
  },
  "urls": {
    "apiOrigin": "http://localhost:8080",
    "apiBaseUrl": "http://localhost:8080/api",
    "publicWebBaseUrl": "http://localhost:4200"
  },
  "features": { "showPublicCatalog": true }
}
```

`ng serve` recompila al cambiar código. Cambiar solo `public/config/config.json` no exige un build de producción: recarga el navegador. El archivo de `public/config/` es el de la máquina de desarrollo. El de cada instalación publicada es el de su carpeta `dist/.../browser/config/`.

## 12. Caché HTTP y CDN

La aplicación pide el archivo con `cache: 'no-store'`. Aun así, un CDN o el servidor pueden guardar una copia vieja.

Para `/config/config.json`:

- Respuesta `Cache-Control: no-store` (o `no-cache` si el servidor debe revalidar siempre).
- No renombres el archivo. La ruta fija es `/config/config.json`.
- Después de sustituirlo, recarga el sitio. Los componentes leen la configuración al abrir la página.
- No hay service worker en este frontend.
- El HTML y los bundles sí pueden cachearse. La configuración, no.

## 13. Actualizar la configuración sin reconstruir Angular

1. Edita `config/config.json` en la carpeta ya publicada.
2. Valida que siga siendo JSON del contrato `1.0`.
3. Publica solo ese archivo.
4. Recarga el navegador.

No ejecutes `ng build` si únicamente cambian nombre, colores, contacto o URLs.
