# config.json de la instalación

Este archivo se publica en `dist/computerElectronicFrontend/browser/config/config.json` y el navegador lo pide en `/config/config.json`.

Para cambiar de instalación, sustituye **solo** este `config.json` dentro de la carpeta ya publicada. Conserva `index.html`, los `.js` y los `.css`. Recarga el navegador. No hace falta volver a ejecutar `ng build`.

La guía completa está en `docs/frontend/INSTALACION.md`.

## Qué editar

- `branding`: nombre, nombre corto, logotipo, favicon, colores hexadecimales y familia CSS.
- `contact`: teléfono, WhatsApp, correo, dirección y sitio web. Un texto vacío oculta ese enlace.
- `urls.apiOrigin`, `urls.apiBaseUrl` y `urls.publicWebBaseUrl`: `http://` o `https://`, sin barra final.
- `installation.environment`: texto libre, sin secretos.
- `features.showPublicCatalog`: obligatorio (`true` o `false`). Hoy no cambia la aplicación.
- `schemaVersion`: exactamente `"1.0"`.

No agregues contraseñas, tokens ni claves. Una clave desconocida invalida el archivo.

## Si el archivo falla

En producción la aplicación no arranca y muestra el error. No usa el contacto ni las URLs de otra instalación.

En desarrollo, si este archivo falta o no valida, se conservan las URLs y la identidad compiladas. Si el archivo es válido, manda sobre el entorno compilado.

## Caché

La petición usa `cache: no-store`. El servidor o el CDN de `/config/config.json` debe responder `Cache-Control: no-store` para no servir una configuración anterior. No renombres el archivo.

## Desarrollo local

`ng serve` lee `public/config/config.json`. Para usar `http://localhost:8080`, pon esas URLs aquí o quita el archivo. El ejemplo de URLs locales está en `docs/frontend/INSTALACION.md`.
