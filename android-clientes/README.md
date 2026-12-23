# Sierra Sur en Línea — app de clientes (Android)

Es el sitio empaquetado como **Trusted Web Activity (TWA)** con
[Bubblewrap](https://github.com/GoogleChromeLabs/bubblewrap): abre
`https://sierrasurenlinea.com.mx/?origen=app` a pantalla completa. Lo que se publica en la web
aparece solo en la app; solo hay que generar una versión nueva si cambia algo de este archivo
(ícono, nombre, colores, accesos directos) o cuando Google Play pida un nivel de API más nuevo
(se sube `BUBBLEWRAP_VERSION` en el workflow).

En el repositorio solo vive **`twa-manifest.json`**. El proyecto Android lo genera el workflow
**Android clientes (TWA)** (`.github/workflows/android-clientes.yml`) con `bubblewrap update` y
`bubblewrap build`, y deja el artefacto `sierrasur-clientes` con:

- `app-release-signed.apk` — para instalar directo en un celular.
- `app-release-bundle.aab` — para subir a Google Play.

| | |
|---|---|
| Paquete | `mx.com.sierrasurenlinea.app` (no se puede cambiar después de publicar) |
| Android mínimo | 7.0 (API 24) · target API 36 (Bubblewrap 1.28) |
| Accesos directos | Pedir taxi (`/giro/transporte`), Encarguitos, TuRamoHoy |
| Ubicación | Delegación de ubicación activada: el permiso lo pide la app, no Chrome |
| Sin Chrome | Abre como pestaña personalizada (`fallbackType: customtabs`) |

Para una versión nueva: sube `appVersionCode` (entero, siempre mayor) y `appVersion` en
`twa-manifest.json`.

## Llave de firma (una sola vez)

La app se firma siempre con **la misma llave**; si se pierde, no se puede actualizar la app en
Play. Se guarda en los secretos de GitHub, **nunca en el repositorio**. Sin los secretos, el
workflow firma con una llave temporal: el APK instala, pero abre con la barra del navegador.

1. Genera la llave en tu PC (PowerShell). `keytool` viene con Android Studio, en
   `C:\Program Files\Android\Android Studio\jbr\bin\`:

   ```powershell
   & "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair `
     -keystore sierrasur.keystore -alias sierrasur -keyalg RSA -keysize 2048 -validity 10000 `
     -dname "CN=Sierra Sur en Linea, O=SSL Tech, L=Miahuatlan, ST=Oaxaca, C=MX"
   ```

   Te pide una contraseña: usa la misma para el almacén y la llave.
2. Guarda `sierrasur.keystore` y la contraseña en un lugar seguro (por ejemplo tu gestor de
   contraseñas y una copia en Drive), fuera de la carpeta del repositorio.
3. Conviértela a texto para GitHub:

   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("sierrasur.keystore")) | Set-Clipboard
   ```

4. En GitHub → *Settings → Secrets and variables → Actions → New repository secret*:
   - `TWA_KEYSTORE_BASE64`: lo que quedó en el portapapeles.
   - `TWA_KEYSTORE_PASSWORD`: la contraseña.
   - `TWA_KEY_PASSWORD`: la misma contraseña (si usaste otra para la llave, esa).
5. Corre el workflow (*Actions → Android clientes (TWA) → Run workflow*). En el resumen del run
   aparece la **huella SHA-256**: va en `frontend/public/.well-known/assetlinks.json`.

## Verificación del dominio (`assetlinks.json`)

Para que la app abra **sin la barra del navegador**, el sitio publica las huellas de las llaves
que firman la app. Lleva dos cuando se publique en Play:

- la de la llave de arriba (APK instalados directo);
- la de **Play App Signing** (Play Console → la app → *Integridad de la app → Firma de apps*),
  porque Google vuelve a firmar lo que se descarga de Play.

```json
[{
  "relation": ["delegate_permission/common.handle_all_urls"],
  "target": {
    "namespace": "android_app",
    "package_name": "mx.com.sierrasurenlinea.app",
    "sha256_cert_fingerprints": ["AA:BB:…:FF (llave propia)", "11:22:…:99 (Play)"]
  }
}]
```

Debe verse en `https://sierrasurenlinea.com.mx/.well-known/assetlinks.json`. Si no coincide, la
app sigue funcionando pero con la barra del navegador.

## Instalar el APK en un celular

Para todos: <https://sierrasurenlinea.com.mx/apps> enlaza el APK del release `apps-prueba`, que el
workflow reemplaza en cada merge a `main`. Para probar un PR:

Actions → *Android clientes (TWA)* → el run más reciente → artefacto `sierrasur-clientes` →
descomprime el ZIP → abre `app-release-signed.apk` y permite "Instalar apps desconocidas".
