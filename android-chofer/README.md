# Sierra Sur Chofer (Android)

App nativa del chofer de taxi, en **Kotlin + Jetpack Compose**. Su trabajo principal es mandar
la ubicación del taxi cada ~10 s **aunque la pantalla esté apagada**, algo que la versión web
(`frontend/src/app/admin/taxis/compartir-ubicacion.ts`) no puede hacer. El pasajero sigue
usando el sitio y la TWA (ver `ANDROID.md` en la raíz).

Usa la misma API que la pantalla web del chofer; no requiere cambios en el backend:

| Endpoint | Para qué |
|---|---|
| `POST /api/auth/entrar` | Iniciar sesión con teléfono y contraseña (token JWT) |
| `GET /api/chofer/hoy` | Turno, unidad y acciones permitidas |
| `POST /api/chofer/estado` | Comida, permiso, regreso o salida |
| `POST /api/chofer/ubicacion` | Última posición (204; 409 si no está en servicio) |
| `DELETE /api/chofer/ubicacion` | El taxi deja de verse en el mapa |

## Qué hace esta primera versión (prototipo)

- Entrar con el **número de celular** del chofer (el "Teléfono (para entrar)" que captura la base en el panel) y su contraseña. Rol `CHOFER`.
- Ver su turno, estado y unidad del día; registrar comida, permiso, regreso y salida.
- **Compartir mi ubicación**: un servicio en primer plano (tipo `location`) con notificación
  fija. Se enciende solo cuando el chofer está `EN_SERVICIO` y se apaga en comida, permiso o al
  terminar el turno; al volver a servicio se vuelve a encender si el chofer lo dejó activado.
- Aviso destacado antes de pedir el permiso de ubicación (lo exige Google Play).
- Tarjeta para excluir la app del ahorro de batería (Xiaomi, Oppo, Samsung…).
- **App y navegador a la vez**: la app manda la ubicación y los viajes se atienden en Mi turno, en el
  navegador (botón **Ver mis viajes**). Vale una sesión de cada uno: si el chofer entra con la app en
  otro celular, solo se cierra la app anterior; si la base le da contraseña nueva, se cierran las dos.
  Mientras la app manda la ubicación, el servidor ignora la del navegador; si la app calla más de
  60 s, el navegador la releva.

Todavía **no** incluye: viajes dentro de la app, mapa, notificaciones push (FCM) ni refresh token. La sesión dura
lo que dure el JWT del backend (8 h); al vencer, la app avisa y pide volver a entrar.

## Datos del proyecto

| | |
|---|---|
| Paquete | `mx.com.sierrasurenlinea.chofer` (debug: `.debug`, se instalan las dos) |
| Android mínimo | 8.0 (API 26) · compila y apunta a API 36 |
| Herramientas | AGP 8.10.1, Gradle 8.11.1, Kotlin 2.1.21, Compose BOM 2025.05.01, JDK 17 |
| API | `apiUrl` en `gradle.properties` (por omisión, la de producción en Render) |

Android Studio puede sugerir versiones más nuevas de AGP o librerías: se pueden aceptar.

## Abrir y correr en tu celular

1. Instala **Android Studio** (trae JDK, SDK y emulador).
2. *File → Open* y elige la carpeta `android-chofer/` (no la raíz del repositorio).
   El repo no trae `gradle-wrapper.jar`; Android Studio usa la versión de
   `gradle/wrapper/gradle-wrapper.properties`. Si quieres `./gradlew` en la terminal, corre una vez
   `gradle wrapper` dentro de `android-chofer/` y sube los archivos que genera.
3. En el celular: *Ajustes → Acerca del teléfono →* toca 7 veces *Número de compilación*;
   luego activa *Depuración USB* en *Opciones de desarrollador*. Conéctalo y dale *Run*.
4. Entra con una cuenta de chofer de prueba de Sitio Azteca (créala en el panel del sitio, sección *Choferes*).

También puedes bajar el APK que genera GitHub Actions (workflow *Android chofer*, artefacto
`sierrasur-chofer-release` con la llave fija o `sierrasur-chofer-debug` sin ella) e instalarlo
directo en el celular. El de `main` queda publicado para todos en
<https://sierrasurenlinea.com.mx/apps> (release `apps-prueba` de GitHub).

## Cómo probar el GPS con la pantalla apagada

1. Que la base te pase lista en el panel del sitio para quedar **En servicio**.
2. En la app, activa *Compartir mi ubicación* y acepta los permisos.
3. Apaga la pantalla y sal a dar una vuelta. En el *Mapa del sitio* del panel, el taxi debe moverse.
4. Prueba también: *Salir a comer* (debe dejar de compartir) y *Ya regresé* (debe volver).

## Estructura

```
app/src/main/java/mx/com/sierrasurenlinea/chofer/
  ChoferApp.kt                 API, sesión y canales de notificación
  datos/Api.kt                 cliente HTTP (OkHttp + kotlinx.serialization)
  datos/Modelos.kt             copias de los DTO del backend
  datos/SesionStore.kt         token y preferencias (DataStore)
  datos/Turno.kt               reglas del turno (probadas en TurnoTest)
  ubicacion/ServicioUbicacion.kt  servicio en primer plano que manda la ubicación
  ui/                          pantallas Compose y ViewModel
```

## Antes de publicar en Google Play

- Firma de release con la llave fuera del repositorio (igual que la TWA).
- Declaración del servicio en primer plano de ubicación en Play Console, con video.
- Ficha de "Seguridad de los datos": ubicación precisa, compartida con el sitio, solo en servicio.
- Cifrar el token guardado y agregar refresh token en el backend (turno de 16 h > JWT de 8 h).
