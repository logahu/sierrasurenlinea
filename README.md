# Sierra Sur en Línea

Sitio web y app (PWA) con varios negocios de Miahuatlán de Porfirio Díaz, Oax.
Cada negocio tiene su página, su color, su catálogo y su WhatsApp:

| Negocio | Ruta | Tipo |
|---|---|---|
| TuRamoHoy (florería) | `/turamohoy` | Venta |
| Belleza (antes Cosméticos) | `/belleza` (`/cosmeticos` redirige) | Venta |
| Renta de Inflables | `/inflables` | Renta (precio por día / por evento) |
| Vinatería | `/vinateria` | Venta, solo mayores de 18 |
| Autos de la Sierra (nombre provisional) | `/autos` | Venta de autos usados y reparados, con galería de fotos |
| Encarguitos | `/encarguitos` | Servicio: mandados y viajes en moto con formulario ("lista del mandado") y tarifas por zona |
| Super Tapicería | `/super-tapiceria` | Cotización: trabajos con fotos de antes y después; el cliente pide precio por WhatsApp mandando fotos (`modo_pedido = COTIZA`, sin carrito) |

```
sierrasurenlinea/
├── backend/    Quarkus 3.40 · REST + Hibernate Panache · PostgreSQL (Neon) + Flyway
└── frontend/   Angular 22 · PWA instalable en el celular
```

Paquetes del backend (`mx.sierrasurenlinea`, ver `docs/superpowers/plans/2026-12-10-refactor-monolito-modular.md`):

```
plataforma/   núcleo que usan todos: avisos, catalogo, clientes, colonias, comun, fotos, historial,
              ordenes (Pedido: la orden de compra, cita, viaje o mandado), seguridad
modulos/      funciones que cada negocio activa: agenda, cobros, lealtad, pedidos, publicidad,
              tablero, taxis, tianguis, whatsapp
```

`ArquitecturaTest` (ArchUnit) revisa en cada build que el núcleo no dependa de los módulos, que los
módulos no se usen entre sí y que no haya ciclos; un negocio nuevo con funciones propias va como
módulo nuevo en `modulos/`.

El núcleo no conoce a los módulos: define contratos que cada módulo implementa como bean
`@ApplicationScoped`. Un módulo nuevo implementa los que le tocan:

| Contrato (núcleo) | Implementarlo si el módulo… |
|---|---|
| `plataforma.clientes.DatosDeCliente` | guarda datos de clientes: los exporta en «Mis datos», puede impedir el borrado de la cuenta y los anonimiza al borrarla (checklist legal) |
| `plataforma.fotos.UsosDeFoto` | guarda URLs de fotos subidas (si no, el panel las ve como sin usar y deja borrarlas) |
| `plataforma.comun.ResumenPedidos` | (solo `pedidos`) da las cifras de pedidos al panel del núcleo |
| `plataforma.catalogo.Patrocinios` | (solo `publicidad`) ordena el directorio por patrocinio |
| `plataforma.ordenes.ReservaDeCita` | (solo `agenda`) aparta la hora al pedir una cita |
| `plataforma.ordenes.Anticipos` | (solo `cobros`) cobra el anticipo en línea de una cita |
| `plataforma.avisos.AvisoAlCliente` | dice el aviso push al cliente a su manera (p. ej. `taxis`: «Tu taxi llegó») |

En el núcleo, cada paquete tiene sus Resources en el subpaquete `resource` (y las tareas de arranque
en `arranque`): son la capa de arriba y nada del núcleo los usa. Las entidades, los contratos y los
servicios van en el paquete o en `model`. `ArquitecturaTest` no permite ciclos entre paquetes,
subpaquetes incluidos.

Para reaccionar a un pedido de otro módulo se escucha el evento síncrono
`plataforma.ordenes.PedidoCambioDeEstado` (p. ej. `agenda` libera la hora al cancelar y `lealtad`
suma al entregar); quien cambia el estado de un pedido lo dispara. Los observadores deben ser
idempotentes.

## Requisitos
- JDK 17 o superior (recomendado 21)
- Maven 3.9+
- Node.js 22+ y npm

## Levantar en local

**1. Backend** (puerto 8080)
```bash
cd backend
mvn quarkus:dev
```
- En local usa H2 en memoria (no hay que instalar nada); en producción, PostgreSQL en Neon.
- API: http://localhost:8080/api/negocios
- Swagger UI: http://localhost:8080/q/swagger-ui
- Pruebas: `mvn test`

**2. Frontend** (puerto 4200, redirige `/api` al backend con `proxy.conf.json`)
```bash
cd frontend
npm install
npm start
```
Abre http://localhost:4200

## API
| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/negocios` | Negocios en orden, con contacto |
| GET | `/api/negocios/{slug}` | Un negocio con sus categorías |
| GET | `/api/negocios/{slug}/productos?categoria={slug}` | Productos del negocio (filtro opcional) |
| GET | `/api/productos/{id}` | Detalle de un producto |
| GET | `/api/productos` · `/api/categorias` | Todo, de todos los negocios |
| POST | `/api/visitas` | Registra una visita a una página (`{ruta, contar}`) y devuelve su total |
| GET | `/api/visitas` | Visitas de todas las páginas (solo el dueño, con sesión) |
| POST | `/api/pedidos` | El sitio registra un encargo (Encarguitos) y recibe su folio; límite de 6 por IP cada 10 min |

### Panel de administración (`/admin`)
Requieren `Authorization: Bearer <token>` (lo obtiene `/api/auth/entrar`).

| Método | Ruta | Quién | Descripción |
|---|---|---|---|
| POST | `/api/auth/entrar` | cualquiera | Correo y contraseña → token de 8 h. 5 intentos fallidos bloquean la cuenta 15 min |
| GET | `/api/auth/yo` | con sesión | Mis datos |
| PUT | `/api/auth/contrasena` | con sesión | Cambiar mi contraseña (`{actual, nueva}`) |
| GET/PUT | `/api/admin/negocios[/{slug}]` | dueño; encargado solo el suyo | Ver y editar contacto, horario, presentación; el dueño también nombre, color y si se muestra |
| PUT | `/api/admin/negocios/{slug}/visible` | dueño | Mostrar u ocultar un negocio en el sitio |
| PUT | `/api/admin/negocios/{slug}/visible-app` | dueño | Mostrar u ocultar un negocio solo dentro de la app (Google Play) |
| GET/POST/PUT | `/api/admin/usuarios[/{id}]` | dueño | Encargados: alta, quitar o devolver acceso, contraseña nueva |
| GET/POST/PUT | `/api/admin/negocios/{slug}/categorias[/{id}]` | dueño; encargado el suyo | Categorías: alta, renombrar, orden |
| GET/POST/PUT | `/api/admin/negocios/{slug}/productos[/{id}]` | dueño; encargado el suyo | Productos o tarifas: alta y edición (incluye ocultos) |
| PUT | `/api/admin/negocios/{slug}/productos/{id}/disponible` | dueño; encargado el suyo | Mostrar u ocultar en el sitio |
| GET/POST/PUT | `/api/admin/negocios/{slug}/restaurantes[/{id}[/platillos[/{id}]]]` | dueño; encargado el suyo | Encarguitos: lugares de comida y sus platillos |
| GET/POST/PUT | `/api/admin/negocios/{slug}/tipos-encargo[/{id}]` | dueño; encargado el suyo | Encarguitos: tarjetas de la lista del mandado (mandado o viaje en moto) |
| GET | `/api/admin/pedidos?activos=true` | dueño, encargado, repartidor | Pedidos en curso (o terminados) según el rol |
| PUT | `/api/admin/pedidos/{id}/estado` | dueño, encargado, repartidor | Aceptar → en camino → entregado; cancelar (no repartidor) |
| GET/POST/DELETE | `/api/admin/push[/clave]` | con sesión | Notificaciones push del celular (Web Push, VAPID) |
| POST | `/api/admin/negocios/{slug}/fotos` | dueño; encargado el suyo | Permiso (URL firmada) para subir una foto a R2 |

Roles: **dueño** (todo) y **encargado** (uno por negocio, solo el suyo). En local entras con
`dueno@sierrasur.local` / `dueno-local-123`. En producción, ver [DEPLOY.md](DEPLOY.md), sección 2.2.

### Visitas
Cada página muestra en el pie, a la derecha y en tono tenue, un "folio" como
`SSL-000184`: es su número de visitas (cada visitante cuenta una vez por sesión).
Para ver todas juntas: `GET /api/visitas` con la sesión del dueño (en la fase 4 se verán en el panel).

## Base de datos
- **Producción:** PostgreSQL en [Neon](https://neon.com) (plan gratuito). La conexión se
  configura con variables de entorno en Render; ver [DEPLOY.md](DEPLOY.md).
- **Esquema y datos:** migraciones de Flyway en `backend/src/main/resources/db/migration`
  (`V1__esquema_inicial.sql`, `V2__datos_iniciales.sql`). Se aplican solas al arrancar.
- **Datos de contacto, productos, precios, categorías y tarifas**: desde el panel, en `/admin`.
- **Cambios de estructura** (tablas, columnas, datos masivos): crea una migración nueva
  con el siguiente número, p. ej. `V3__whatsapp_reales.sql`. **No edites** migraciones que
  ya se aplicaron: Flyway las detecta y el backend no arranca.

## Personalizar los negocios
Lo que define a cada negocio (en las migraciones, ver arriba):
- **Nombre, eslogan, color, WhatsApp, teléfono, dirección y horario**: tabla `negocio`.
  El WhatsApp va con lada internacional y sin espacios (`5219511234567`).
  Todos usan por ahora el `525540485363`; se cambia por negocio desde el panel.
- **Agregar un negocio nuevo**: un `INSERT` en `negocio` y sus categorías; el menú y la
  portada lo muestran solos. `tipo` es `VENTA` o `RENTA`; `solo_mayores_edad` muestra el aviso +18.
- **Productos de renta**: `unidad_precio` (`por día`, `por evento`) y `caracteristicas`
  separadas por `|` (`Medidas: 4 × 4 m|Capacidad: 8 niños`).

## Diseño de cada negocio
La portada tiene su propio estilo ("la calle de los rótulos") y cada negocio tiene un
tema visual en `frontend/src/app/catalogo/temas/` (`_turamohoy.scss`, `_belleza.scss`,
`_inflables.scss`, `_vinateria.scss`). El tema se elige por el `slug` del negocio; un
negocio nuevo usa el estilo base hasta que se le cree su archivo de tema y se agregue
en `catalogo-page.scss` y `producto-page.scss`.

## Cambiar las imágenes
Desde el panel: en cada producto (y en "Datos del negocio" para la portada), **Subir foto**.
El navegador la recorta cuadrada, la reduce a 800×800 y la comprime (WebP) antes de subirla
a Cloudflare R2 (ver DEPLOY.md). Las imágenes de ejemplo siguen en `frontend/public/img/`.

## Calidad
Cada push corre **GitHub Actions** (`.github/workflows/ci.yml`): compila y prueba el
backend con Maven (con H2 y contra un PostgreSQL real) y el frontend con Angular.

## Próximas fases
1. ✅ Catálogo con imágenes
2. ✅ Varios negocios con contacto por WhatsApp
3. Panel de administración: ✅ fase 1 (acceso, encargados, datos de cada negocio),
   ✅ fase 2 (catálogo, categorías y tarifas), ✅ fase 3 (fotos en Cloudflare R2);
   faltan visitas y bitácora
4. Carrito y pedidos (con fecha y dirección de entrega; disponibilidad de inflables)
5. Pagos (Mercado Pago, transferencia, contra entrega)
6. ✅ Dominio propio: `sierrasurenlinea.com.mx` (ver DEPLOY.md, sección Dominio)

## Publicar en internet
Ver [DEPLOY.md](DEPLOY.md): frontend en Cloudflare y backend en Render, ambos gratis.
