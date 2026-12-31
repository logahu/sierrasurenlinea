# Publicar Sierra Sur en Línea gratis

| Parte | Servicio | URL resultante |
|---|---|---|
| Backend (Quarkus) | Render, plan Free | `https://turamohoy-api.onrender.com` |
| Base de datos (PostgreSQL) | Neon, plan Free | — |
| Frontend (Angular PWA) | Cloudflare Workers | `https://sierrasurenlinea.com.mx` |

Ninguno de los dos pide tarjeta. Ambos despliegan solos cada vez que haces `git push`.

> **Arranque en frío:** el backend gratuito se duerme tras 15 min sin visitas y
> tarda ~1 min en despertar. La app muestra un aviso mientras tanto y, una vez
> abierta, el service worker guarda el catálogo para verlo aunque no haya red.

---

## 1. Subir el código a GitHub

1. Crea un repositorio en GitHub (puede ser privado), p. ej. `turamohoy`.
2. En la carpeta `turamohoy/` (la que contiene `backend/`, `frontend/` y `render.yaml`):

```bash
git init
git add .
git commit -m "Fase 1: catálogo"
git branch -M main
git remote add origin https://github.com/TU_USUARIO/turamohoy.git
git push -u origin main
```

## 2. Backend en Render

1. Entra a https://render.com y regístrate con tu cuenta de GitHub.
2. **New → Blueprint**, elige el repositorio `turamohoy`. Render lee `render.yaml`
   y propone el servicio `turamohoy-api` con plan Free. Confirma.
3. El primer build tarda varios minutos (descarga dependencias de Maven y arma la imagen Docker).
4. Al terminar, abre `https://<tu-servicio>.onrender.com/api/categorias`; debes ver el JSON.
5. **Anota la URL exacta** que te asignó Render. Si el nombre `turamohoy-api` ya
   estaba ocupado, será algo como `turamohoy-api-x7k2.onrender.com`.

## 2.1 Base de datos en Neon (PostgreSQL gratis)

El backend guarda negocios, categorías y productos en PostgreSQL. Las tablas y los datos
iniciales los crea **Flyway** solo, la primera vez que arranca.

1. Entra a https://neon.com y regístrate con tu cuenta de GitHub (el plan Free no pide tarjeta).
2. Crea un proyecto `sierrasurenlinea`. En **Region** elige la más cercana a la región de
   tu servicio en Render (Render → tu servicio → *Settings → Region*).
3. En el proyecto, abre **Connect** y copia los datos de conexión: *host*, *database*,
   *role* (usuario) y *password*.
4. En Render → `turamohoy-api` → **Environment** agrega estas variables (como secretas):

| Variable | Valor |
|---|---|
| `QUARKUS_DATASOURCE_JDBC_URL` | `jdbc:postgresql://<host>/<database>?sslmode=require` |
| `QUARKUS_DATASOURCE_USERNAME` | `<role>` |
| `QUARKUS_DATASOURCE_PASSWORD` | `<password>` |

   El host es el de Neon, algo como `ep-xxxx-xxxx.us-east-2.aws.neon.tech`. **Nunca** pongas
   estos valores en el repositorio ni en el chat.
5. Guarda (Render redespliega). En el log del deploy debes ver que Flyway aplicó
   `V1__esquema_inicial` y `V2__datos_iniciales`.

> **Cambiar datos** (WhatsApp reales, precios, productos): se hace con una migración nueva
> en `backend/src/main/resources/db/migration`, p. ej. `V3__whatsapp_reales.sql`.
> No edites `V1` ni `V2`: ya se aplicaron y Flyway rechaza cambios en ellas.

## 2.2 Panel de administración (`/admin`)

El panel necesita tres variables más en Render → `turamohoy-api` → **Environment**:

| Variable | Valor |
|---|---|
| `JWT_SECRETO` | Un valor aleatorio largo (mínimo 32 caracteres). Usa **Generate** de Render. Firma las sesiones; si lo cambias, todos tienen que volver a entrar. |
| `ADMIN_CORREO` | Tu correo: con él entras como dueño. |
| `ADMIN_CONTRASENA` | Tu contraseña inicial (mínimo 10 caracteres). |

Sin `JWT_SECRETO` el backend nuevo no arranca (Render sigue sirviendo la versión anterior).
La cuenta del dueño se crea sola en el primer arranque; después de eso `ADMIN_CONTRASENA` ya
no se usa (puedes borrarla) y la contraseña se cambia en el panel, en **Mi cuenta**.

Luego entra a `https://<tu-sitio>/admin`, y en **Encargados** da de alta a uno por negocio.
**Nunca** pongas estos valores en el repositorio ni en el chat.

## 3. Apuntar el frontend a tu backend

Si la URL de Render **no** es `turamohoy-api.onrender.com`, edita
`frontend/src/environments/environment.ts`:

```ts
export const environment = {
  apiUrl: 'https://TU-SERVICIO.onrender.com/api',
};
```

y haz commit + push.

## 4. Frontend en Cloudflare Workers

1. Entra a https://dash.cloudflare.com y crea una cuenta gratuita.
2. **Workers & Pages → Create → Connect to Git** y elige el repositorio. Ya incluye
   `frontend/wrangler.jsonc`.
3. En **Settings → Build** usa:

| Campo | Valor |
|---|---|
| Root directory | `frontend` |
| Build command | `npm run build` |
| Deploy command | `npx wrangler deploy` |

El sitio quedará en `https://sierrasurenlinea.<tu-cuenta>.workers.dev`; `render.yaml`
solo permite en CORS la cuenta `hugo-logarcia`: con otra, cambia `CORS_ORIGINS`.

Las cabeceras de seguridad están en `frontend/public/_headers`.

## 5. Probar e instalar en el celular

- Abre `https://sierrasurenlinea.com.mx` en el celular.
- **Android (Chrome):** menú ⋮ → *Instalar app*.
- **iPhone (Safari):** botón Compartir → *Agregar a pantalla de inicio*.

## Problemas comunes

| Síntoma | Causa probable | Solución |
|---|---|---|
| "No pudimos cargar el catálogo" y en la consola dice CORS | El dominio del sitio no está en `CORS_ORIGINS` | Ajusta la variable en Render |
| Carga eterna la primera vez | El backend estaba dormido | Espera ~1 min; es normal en el plan Free |
| 404 en `/api/...` | `apiUrl` sin `/api` al final | Revisa `environment.ts` |
| El build de Cloudflare falla en "Inlining of fonts" | Fallo temporal al descargar Google Fonts | Reintenta el deploy |

## Cuando tengas dominio propio

- **Workers & Pages → tu Worker → Settings → Domains & Routes:** agrega `www.tudominio.com.mx`.
- **Render → Settings → Custom Domains:** agrega `api.tudominio.com.mx` y actualiza
  `environment.ts` y `CORS_ORIGINS` con los nuevos dominios.

## Dominio propio: sierrasurenlinea.com.mx

Los `.com.mx` no se pueden registrar en Cloudflare, pero sí se pueden **administrar** ahí
(gratis) cambiando los nameservers en el registrador.

1. **Cloudflare → Add a domain** → `sierrasurenlinea.com.mx` → plan **Free**. Cloudflare
   te da dos nameservers (p. ej. `xxx.ns.cloudflare.com`).
2. **En tu registrador** (donde compraste el dominio) → DNS / Nameservers → reemplaza
   los suyos por los dos de Cloudflare. Tarda de minutos a 24 h; Cloudflare te avisa por
   correo cuando el dominio queda **Active**.
3. **Workers & Pages → sierrasurenlinea → Settings → Domains & Routes → Add → Custom
   domain**: agrega `sierrasurenlinea.com.mx` y luego `www.sierrasurenlinea.com.mx`.
   Cloudflare crea los registros DNS y el certificado HTTPS solo.
4. **Render → turamohoy-api → Environment → CORS_ORIGINS**: agrega al inicio
   `https://sierrasurenlinea.com.mx,https://www.sierrasurenlinea.com.mx,` (sin quitar lo
   que ya tiene) y guarda. Sin esto el sitio carga pero no muestra el catálogo.
5. (Opcional) **Que www lleve al dominio sin www**: Cloudflare → el dominio → Rules →
   Redirect Rules → plantilla "Redirect from WWW to root".

La dirección `*.workers.dev` sigue funcionando; se puede desactivar después en
Domains & Routes.

## Fotos en Cloudflare R2 (panel, fase 3)

Las fotos se suben desde el panel directo a un bucket de R2 (10 GB gratis) y se ven en
`https://fotos.sierrasurenlinea.com.mx/...`.

1. **Cloudflare → R2 → Crear bucket**: nombre `sierrasurenlinea-fotos`, ubicación automática.
2. **El bucket → Configuración → Dominio personalizado → Agregar**: `fotos.sierrasurenlinea.com.mx`.
3. **El bucket → Configuración → Política de CORS → Agregar** y pega:
   ```json
   [
     {
       "AllowedOrigins": [
         "https://sierrasurenlinea.com.mx",
         "https://www.sierrasurenlinea.com.mx",
         "https://sierrasurenlinea.hugo-logarcia.workers.dev",
         "http://localhost:4200"
       ],
       "AllowedMethods": ["PUT"],
       "AllowedHeaders": ["content-type"],
       "MaxAgeSeconds": 3600
     }
   ]
   ```
4. **R2 → Información general → Administrar tokens de API → Crear token de API de cuenta**:
   permiso **Lectura y escritura de objetos**, solo para el bucket `sierrasurenlinea-fotos`.
   Copia el **ID de clave de acceso** y la **clave de acceso secreta** (la secreta se
   muestra una sola vez).
5. **Render → turamohoy-api → Environment**, agrega:

| Variable | Valor |
|---|---|
| `R2_CUENTA` | El id de tu cuenta de Cloudflare (está en la URL del panel: `dash.cloudflare.com/<id>/...`) |
| `R2_LLAVE_ACCESO` | ID de clave de acceso del paso 4 |
| `R2_LLAVE_SECRETA` | Clave de acceso secreta del paso 4 |
| `R2_BUCKET` | `sierrasurenlinea-fotos` |
| `R2_URL_PUBLICA` | `https://fotos.sierrasurenlinea.com.mx` |

Sin estas variables el sitio funciona igual, pero el panel avisa que las fotos no están
configuradas. Las fotos que se reemplazan se quedan en el bucket (no estorban).

## Pedidos en tiempo real

- Los encargos de Encarguitos se registran en la base y aparecen en `/admin/pedidos`
  (encargados y repartidores). El panel se actualiza cada 15 s y suena con cada pedido nuevo.
- **Notificaciones push:** cada persona entra al panel desde su celular, lo instala
  ("Sierra Sur Pedidos": menú del navegador → Instalar app) y toca **Activar notificaciones**.
  Las llaves VAPID se generan solas y se guardan en la base (tabla `ajuste`); no hay que configurar nada.
- **Repartidores:** Panel → Equipo → Agregar persona → rol *Repartidor*.
- **Recomendado:** subir el backend al plan **Starter** de Render. En el plan gratis el servidor
  se duerme a los 15 min; el primer pedido después de eso tarda hasta un minuto en registrarse
  (el cliente no espera: WhatsApp se abre igual y el pedido llega cuando el servidor despierta).


## Cuentas de clientes y aviso de privacidad

- Para hacer un pedido el cliente necesita cuenta (teléfono + contraseña). Se registra en `/cuenta/registro`
  y debe aceptar el aviso de privacidad; queda guardada la fecha y la versión que aceptó.
- **Pendiente:** llenar los datos del responsable en `frontend/src/app/cuenta/privacidad-page.ts`
  (`[NOMBRE]`, `[DOMICILIO]`, `[CORREO]`). Si cambias el texto del aviso, sube también
  `VERSION_PRIVACIDAD` en `ClienteResource.java`. Conviene que un abogado lo revise.
- Panel → Usuarios: pestañas **Equipo** (hasta 2 administradores, encargados y repartidores) y
  **Clientes**. Nada se borra: "Quitar acceso" es una baja lógica y se puede revertir.

## Pedidos con carrito (todos los negocios)

- Cada negocio que vende o renta tiene carrito: botón "+" en el catálogo, "Agregar al pedido" en el
  producto y la página `/<negocio>/pedido` para confirmar. Se registra en el panel con folio
  (TUR-00015, INF-…, AUT-…) y se abre WhatsApp con el pedido escrito.
- Cómo se pide depende del negocio (`negocio.modo_pedido`): COMPRA (domicilio o recoger),
  RENTA (fecha y lugar del evento) y CITA (autos: día de la visita).
- Avisos push: administradores, encargado del negocio, repartidores del negocio y, si es a domicilio,
  los repartidores generales (Panel → Usuarios → Repartidor con "Todos los negocios").

## Historial, fotos y recuperación del administrador

- **Historial** (Panel → Historial): cada cambio queda registrado con quién y cuándo. No se edita ni se borra.
  El encargado ve solo lo de su negocio.
- **Fotos** (Panel → negocio → Fotos): muestra dónde se usa cada foto. Las que no se usan se pueden borrar
  para liberar espacio en R2; el registro queda en el historial.
- **¿Olvidaste la contraseña del administrador?** Lo más fácil es entrar con el otro administrador y ponerle una
  contraseña nueva en Usuarios. Si no hay otro: en Render agrega `ADMIN_REINICIAR=true`, `ADMIN_CORREO` (tu correo
  del panel) y `ADMIN_CONTRASENA` (la nueva, mínimo 10 caracteres), espera a que reinicie, entra y **borra
  las tres variables**. Después cambia la contraseña en Mi cuenta.

## Usuarios de prueba

En **Panel → Usuarios → Equipo**, al final, la tarjeta **🧪 Usuarios de prueba**:

- **Crear usuarios de prueba**: 10 clientes probadores (teléfonos 5550000001–010), un encargado para cada
  negocio sin encargado (5550002 + id del negocio) y 8 repartidores generales (5550000101–108). Todos con
  «🧪 PRUEBA» en el nombre. Las contraseñas se muestran **una sola vez** (Copiar todo / Descargar CSV);
  si se pierden, se vuelve a pulsar y las cuentas de prueba reciben otra contraseña. Nunca toca cuentas reales.
- **Quitar acceso a los usuarios de prueba**: baja lógica de todas (columna `de_prueba`, migración V22).

## Colonias

- Migración **V23**: tabla `colonia` cargada con las 84 colonias, barrios, fraccionamientos y rancherías de
  Miahuatlán del Catálogo Nacional de Códigos Postales (Correos de México), y `pedido.colonia` / `pedido.colonia_otra`.
- Al pedir (Encarguitos y carrito a domicilio o renta) el cliente elige su colonia; si no está, elige «Otra» y la
  escribe. Esa queda como **solicitud** y los administradores reciben una notificación.
- **Panel → Colonias** (solo administradores): asignar a cada colonia su **tarifa de Encarguitos** (por nombre de la
  tarifa, p. ej. «Centro»; así sirve para mandados y viajes si las tarifas se llaman igual), agregar, editar, eliminar y
  aprobar o descartar las solicitudes. Con tarifa asignada, el precio del encargo se pone solo; sin tarifa, el cliente
  elige la zona como antes.

## Comida a domicilio por persona

- Migración **V24**: `platillo.opciones` (grupos de opciones en JSON) y en `pedido_linea` los campos `platillo_id`,
  `persona`, `detalle` (opciones elegidas) y `nota`.
- **Panel → Negocios → Encarguitos → Comida → ⚙️ Opciones** en cada platillo: grupos «Elige 1» o «Varias» (con máximo),
  obligatorios u opcionales, con precio extra por opción y casilla «Hay» para lo agotado. «Copiar grupos de…» reutiliza
  los de otro platillo del mismo lugar.
- El cliente elige **para quién** es cada platillo («Para ti», «＋ Pedir para alguien más»), arma cada uno con sus
  opciones y nota, y el pedido llega al panel y a WhatsApp separado por persona.
- El servidor revisa las opciones y **calcula el total con los precios del menú** (más la tarifa de la zona); el total
  que manda el navegador no se usa para comida.

## Mi historial (clientes)

- **Mi cuenta → Ver mi historial completo** (`/cuenta/historial`): todos los pedidos con filtros (En curso, Entregados,
  Cancelados), detalle de cada uno (también por persona en comida) y «Volver a pedir»; y la pestaña **Actividad**, con lo que
  hizo el cliente y lo que el equipo hizo en sus pedidos o su cuenta (sin decir quién del equipo).
- Desde ahora se anotan en la bitácora: crear cuenta, iniciar sesión, actualizar datos, cambiar contraseña y
  activar/desactivar avisos (también se ven en Panel → Historial).
- Servicios: `GET /api/clientes/historial?estado=&pagina=` y `GET /api/clientes/actividad?pagina=`.

## Ubicación de los negocios

- Migración **V25**: en `negocio`, `atencion_en_local`, `colonia`, `referencias`, `lat` y `lng` (todo opcional). Los
  negocios que ya tenían dirección quedan «con local»; los demás, «solo en línea».
- **Panel → Negocio → Datos → Ubicación y atención**: «Tiene local» (dirección, colonia, referencias y pin en el mapa) o
  «Solo en línea».
- En el sitio: franja bajo el nombre del negocio («📍 dirección · horario · Ver ubicación ↓» o «💻 Atención solo en
  línea») y tarjeta **Datos del negocio** con mapa (se carga al llegar a ella), «Cómo llegar», WhatsApp y Llamar; o la
  leyenda de atención solo en línea. Si el negocio es solo en línea, el sitio no recibe su dirección ni su ubicación.

## Recepcionista IA por WhatsApp

Contesta el WhatsApp de cada negocio con agenda: da servicios y horarios, aparta, consulta y cancela citas. Es
la misma para todos los negocios; los datos salen de la base y el negocio se reconoce por su número.

1. **Variables en Render:** `WHATSAPP_TOKEN`, `WHATSAPP_APP_SECRET`, `WHATSAPP_VERIFY_TOKEN` (Meta) y
   `ANTHROPIC_API_KEY`. Opcional: `ANTHROPIC_MODELO` (por omisión `claude-haiku-5-5`). Sin la llave de
   Anthropic la recepcionista no contesta nada.
2. **Webhook en Meta:** `<API_URL>/api/whatsapp/webhook`, campos `messages` y `smb_message_echoes`.
3. **Conectar el negocio:** Panel → el negocio → «Recepcionista de WhatsApp». Ahí se ve qué falta, se guarda el
   Phone number ID (solo el administrador), se prueba con Meta y se prende. El encargado puede preparar antes el trato y las reglas.
4. **Avisos:** el encargado debe activar las notificaciones del panel. Cuando la recepcionista pasa un chat a
   una persona (o falla), le llega el aviso con el motivo y queda en la bitácora.

El plan gratuito de Render se duerme: el primer mensaje puede tardar en contestarse. Para producción, Starter.

## Recordatorio de cita por WhatsApp

Un día antes de cada cita, el servidor manda al cliente la plantilla `recordatorio_cita` desde el
número de WhatsApp del negocio, con botones **Confirmar**, **Cambiar horario** y **Cancelar**. Cada
cita recibe a lo más uno, y no se manda si la cita se apartó hace menos de 12 horas. Corre cada hora.

1. **Crear la plantilla en Meta** (WhatsApp Manager → Plantillas de mensajes), categoría
   **Utilidad**, idioma **Español (MEX)** (`es_MX`), nombre `recordatorio_cita`:
   - Cuerpo: `Hola {{1}}, te recordamos tu cita en {{2}}: {{3}}. ¿Nos confirmas que vienes?`
     (`{{1}}` primer nombre, `{{2}}` negocio, `{{3}}` «Martes 1 de diciembre, 10:00 a 11:00 con Rosa»).
   - Tres botones de **respuesta rápida**, en este orden: `Confirmar`, `Cambiar horario`, `Cancelar`.
   Meta la revisa (suele tardar minutos u horas). Se crea en la cuenta de WhatsApp Business de cada número.
2. **Prenderlo por negocio:** `agenda_config.recordatorios` (viene apagado porque Meta cobra cada
   plantilla, ~MX$0.16). Por ahora se prende con `PUT /api/admin/agenda/negocios/{slug}/configuracion`
   enviando `"recordatorios": true`; el interruptor del panel llega con el paso 8 del refactor.
3. **El negocio necesita su número conectado** (Panel → WhatsApp, `whatsapp_config`). Sin número no se
   manda nada. La recepcionista IA puede estar apagada: los botones se contestan igual.

Qué pasa con cada botón:
- **Confirmar:** se guarda la respuesta, el cliente recibe «Tu cita quedó confirmada» y el negocio un aviso push.
- **Cambiar horario:** el cliente recibe el enlace `/cita/<token>`, donde elige otro día y hora.
- **Cancelar:** la cita se cancela, la hora queda libre y el negocio recibe un aviso push.

La página `/cita/<token>` también sirve sola (sin WhatsApp): ver, confirmar, cambiar o cancelar.
Variables: `sierrasur.agenda.plantilla-recordatorio` (nombre de la plantilla) y
`sierrasur.whatsapp.idioma-plantillas` (por omisión `es_MX`).

## Aviso de retoque por WhatsApp

A los N días de una cita **realizada**, el servidor invita al cliente a volver (p. ej. retoque de
pestañas a los 15 días) con la plantilla `aviso_retoque`, botones **Apartar mi cita**, **Ahora no** y
**No recibir avisos**.
Una vez por cita, de 10:00 a 19:00, y no si el cliente ya apartó otra cita en el negocio. Si el aviso
tocaba hace más de 7 días ya no se manda (así no le llegan avisos viejos al prenderlo).

1. **Plantilla en Meta**, categoría **Marketing** (invita a comprar; Meta la cobra a ~MX$0.73),
   idioma `es_MX`, nombre `aviso_retoque`:
   - Cuerpo: `Hola {{1}}, en {{2}} ya te toca tu {{3}}. ¿Te apartamos tu cita?`
     (`{{1}}` primer nombre, `{{2}}` negocio, `{{3}}` servicio, p. ej. «Retoque de pestañas»).
   - Tres botones de respuesta rápida, en este orden: `Apartar mi cita`, `Ahora no`, `No recibir avisos`.
   Al ser una promoción, solo se manda a clientes con `acepta_promociones` (regla 6 del checklist
   legal); «No recibir avisos» apaga ese permiso (es la baja que pide la regla).
2. **Días por servicio:** `PUT /api/admin/agenda/negocios/{slug}/retoques/{productoId}` con
   `{"dias": 15}` (7 a 365; `null` lo quita). `GET …/retoques` lista los servicios con sus días.
   La pantalla del panel llega con el paso 8 del refactor.
3. El negocio necesita su número de WhatsApp conectado. Variable: `sierrasur.agenda.plantilla-retoque`.
