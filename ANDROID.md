# App de Android (Google Play)

La app es el mismo sitio empaquetado como **Trusted Web Activity (TWA)**: abre
`https://sierrasurenlinea.com.mx` a pantalla completa, sin barra del navegador, y usa la
misma API y base de datos. Cada cambio publicado en la web aparece solo en la app; solo
hay que subir una versión nueva a Play si cambian el ícono, el nombre o el paquete.

## 1. Cuenta de Google Play Console
- https://play.google.com/console → pago único de 25 USD.
- **Cuenta personal nueva:** antes de publicar exige una **prueba cerrada con al menos 12
  personas durante 14 días seguidos**. **Cuenta de organización** (RFC + número D-U-N-S): no.

## 2. Generar el paquete (Bubblewrap, en GitHub Actions)
El paquete ya no se arma a mano en PWABuilder: el workflow **Android clientes (TWA)** lo genera
con Bubblewrap a partir de `android-clientes/twa-manifest.json` y deja el `.apk` y el `.aab`
como artefacto. La llave de firma vive en los secretos `TWA_KEYSTORE_*` del repositorio.
Los pasos (crear la llave, guardarla en GitHub, versiones) están en `android-clientes/README.md`.

## 3. Verificar el dominio (para que no salga la barra del navegador)
1. Junta las huellas SHA-256: la de tu llave (sale en el resumen del workflow) y, cuando
   publiques, la de Play Console → la app → **Configuración → Integridad de la app → Firma de apps**.
2. Pásala para ponerla en `frontend/public/.well-known/assetlinks.json` (ya tiene la de la llave propia; falta la de Play):
   ```json
   [{
     "relation": ["delegate_permission/common.handle_all_urls"],
     "target": {
       "namespace": "android_app",
       "package_name": "mx.com.sierrasurenlinea.app",
       "sha256_cert_fingerprints": ["AA:BB:...:FF"]
     }
   }]
   ```
3. Debe verse en `https://sierrasurenlinea.com.mx/.well-known/assetlinks.json`.

## 4. Ficha de Play
- Ícono 512×512: `frontend/public/icons/icon-512x512.png`.
- Imagen destacada 1024×500 y al menos 2 capturas de pantalla del celular.
- Descripción, categoría (Compras), política de privacidad (URL) y clasificación de contenido.
  La vinatería obliga a declarar venta de alcohol: clasificación para mayores de edad o
  dejar fuera la sección en la app.
