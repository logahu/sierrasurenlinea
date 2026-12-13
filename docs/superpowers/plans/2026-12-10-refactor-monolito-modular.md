# Plan: refactor del backend a monolito modular

Fecha: 10 de diciembre de 2026. Base revisada: `main` en `d7ce53b` (PR #45).
Objetivo: que agregar un negocio nuevo, con sus propias tablas y servicios, no obligue a tocar
los demás módulos ni a desplegar para darlo de alta; y que cualquier módulo pueda separarse
después como servicio propio si su carga lo pide.

**Decisión:** se queda un solo backend Quarkus (monolito modular). No se pasa a microservicios:
cada servicio extra en Render cuesta $7 USD/mes y agrega operación. Se extrae un servicio solo
cuando un módulo tenga carga o ritmo distinto (candidatos: `taxis`, `whatsapp` + `recepcion`).

## Diagnóstico (10/dic/2026)

| # | Problema | Evidencia | Efecto al crecer |
|---|---|---|---|
| 1 | Ciclos entre módulos | `admin ↔ catalogo`, `admin ↔ historial`, `clientes ↔ pedidos`, `pedidos ↔ agenda`, `pedidos ↔ cobros`; el núcleo importa funciones (`clientes → pedidos`, `clientes → lealtad`, `colonias → pedidos`) | Cada negocio nuevo toca código de los demás; no se puede separar ni probar un módulo solo |
| 2 | `Negocio` acumula columnas por función | `agendaActiva`, `botActivo`, `waPhoneNumberId`, `horarioCitas`, `minutosCita`, `video*`, `videosProceso`, `topeAdelanto`, `soloMayoresEdad`, `modoPedido`; `esTaxi()` decide por el slug del giro | Cada requisito nuevo es otra columna en la tabla que usan todos |
| 3 | Altas de negocios por migración | `V4`, `V11`, `V26`, `V34`, `V39`, `V45` hacen `INSERT INTO negocio` | Dar de alta un cliente exige un despliegue; datos y esquema mezclados |
| 4 | Lógica en los Resources | `TaxiPanelResource` 742 líneas, `PedidoResource` 493 | No se reutiliza desde scheduler, WhatsApp u otro servicio |
| 5 | Nombres heredados | paquete `mx.turamohoy`, artefacto `turamohoy-backend`, servicio `turamohoy-api` | Confusión; renombrar sale más caro cada mes |
| 6 | Panel del frontend en una sola carpeta | `frontend/src/app/admin/` con 72 archivos de todos los módulos | Mismo acoplamiento que en el backend |

## Estructura objetivo

```
mx.sierrasurenlinea
├── plataforma/   núcleo: negocio, giro, usuarios/auth, clientes, fotos, bitácora, colonias, ajustes
│                 (no importa nada de modulos/)
└── modulos/      cada uno depende solo de plataforma/
    ├── pedidos/  agenda/  cobros/  lealtad/  publicidad/  tablero/
    ├── taxis/    tianguis/  whatsapp/  recepcion/
    └── <nuevo>/
```

Reglas:
- **Núcleo → módulos: prohibido.** Si el núcleo necesita avisar algo, publica un evento CDI.
- **Módulo → módulo: prohibido.** Se comunican por eventos (`Event<PedidoCreado>`, `@Observes`)
  o por una interfaz que vive en el núcleo y que el módulo implementa.
- **Resources = solo HTTP** (validación, DTOs, códigos). La lógica va en servicios `@ApplicationScoped`.
- **Funciones por negocio** en `negocio_modulo (negocio_id, modulo, activo, config JSONB)` o en
  tablas de configuración del propio módulo (`agenda_config`, `whatsapp_config`…).
  `Negocio` queda con identidad, contacto y apariencia.
- **Datos por módulo:** un schema de PostgreSQL por módulo en la misma base de Neon
  (`taxis.*`, `tianguis.*`…), cada uno con su carpeta de Flyway. Separar la base después es
  mover un schema, no desenredar tablas.
- **Altas de negocios desde el panel.** Las migraciones solo cambian el esquema; los datos de
  ejemplo van en una semilla de desarrollo.

## Pasos

Cada paso es una rama `refactor/paso-N-…` con su PR; CI en verde antes del merge. Ningún paso
cambia el comportamiento para los visitantes.

1. **Medir y congelar (ArchUnit).** `ArquitecturaTest` con 4 reglas congeladas: sin ciclos entre
   paquetes, el núcleo no depende de los módulos, los módulos no dependen entre sí y nadie llama
   a un Resource. Las violaciones actuales quedan en `backend/src/test/resources/archunit_store`
   como línea base; una violación nueva rompe el CI. Cada paso siguiente debe **achicar** ese registro.
2. **Renombrar y reacomodar paquetes.** `mx.turamohoy` → `mx.sierrasurenlinea.plataforma.*` y
   `mx.sierrasurenlinea.modulos.*`; artefacto `sierrasurenlinea-backend`. Separar en `admin` lo que
   es auth/usuarios (núcleo) de las pantallas de catálogo y comida (van con su módulo).
   El servicio de Render conserva su nombre y URL para no romper la app ni el webhook de Meta.
   Actualizar las reglas de ArchUnit a los paquetes nuevos y regenerar el registro en el mismo PR.
3. **Romper los ciclos.**
   - **3a. El núcleo sin módulos (hecho).** Contratos en el núcleo que implementan los módulos:
     `DatosDeCliente` (Mis datos / borrar cuenta), `UsosDeFoto`, `ResumenPedidos`, `Patrocinios`
     (con `@DefaultBean` vacío si el módulo no está). «Mis pedidos», el historial del cliente y
     sus avisos push pasan a `modulos.pedidos` con las mismas rutas; `Ubicacion` a
     `plataforma.comun`. Núcleo → módulos queda en 0.
   - **3b. Módulos entre sí (hecho).** Decisión (11/dic/2026): `Pedido` es la orden genérica de la
     plataforma (compra, cita, viaje, mandado), así que sube al núcleo: `Pedido`, `PedidoLinea`,
     `EstadoCambiado` → `plataforma.ordenes`; `Notificador` y push → `plataforma.avisos`;
     `Ajuste`, `LimitePedidos` y la hora (`Hora`) → `plataforma.comun`. Lo que era lógica de un
     módulo usada por otro: evento síncrono `PedidoCambioDeEstado` (agenda libera, lealtad suma) y
     contratos `ReservaDeCita` (agenda), `Anticipos` (cobros), `AvisoAlCliente` (taxis).
     `recepcion` (las citas para la recepcionista de WhatsApp) se integra en `agenda`.
     Sin cambios en tablas. Módulos entre sí queda en 0.
4. **Capa de servicios.**
   - **4a–4c (hecho).** Taxis: `Flota`, `TurnoDelDia`, `TaxiDtos` (`TaxiPanelResource` 768 → 277
     líneas). Pedidos: `RegistroDePedidos`, `PedidoDtos` (`PedidoResource` 469 → 85). Tianguis
     público: `CatalogoTianguis`, `PublicacionesTianguis` (`TianguisResource` 422 → 154). Reglas
     puras probadas sin Quarkus ni base (`FlotaTest`, `RegistroDePedidosTest`,
     `ReglasTianguisTest`). Ningún código depende de un Resource (regla 4 en 0).
   - **4d (hecho).** Núcleo en capas: los Resources del núcleo viven en subpaquetes `resource` y el
     arranque en `seguridad.arranque`; la regla de ciclos ahora mide por paquete completo y queda
     en **0**. Panel: `ModeracionTianguis` + `PadronTianguis` (`AdminTianguisResource` 429 → 227),
     `PanelAgenda` + `AgendaDtos` (`AdminAgendaResource` 367 → 123), `ProgramaLealtad` +
     `LealtadDtos` (`AdminLealtadResource` 361 → 133; `LealtadClienteResource` ya no usa otro
     Resource), `CatalogoDeNegocio` + `CatalogoAdminDtos` (`AdminCatalogoResource` 338 → 111).
     Reglas puras probadas sin Quarkus ni base (`PanelAgendaTest`, `ProgramaLealtadTest`,
     `ReglasPanelTianguisTest`, `CatalogoDeNegocioTest`). Mismo JSON y mismas URLs.
5. **`negocio_modulo` y configuración por módulo.** Se hace en tres partes (expandir y luego
   contraer), para que cada despliegue se pueda revertir:
   - **5a. Módulos prendidos (hecho).** Migración `V49__negocio_modulo`: tabla
     `negocio_modulo (negocio_id, modulo, activo)`, llenada con `agenda_activa`, `bot_activo` y
     «giro transporte → taxis». `Negocio.tieneModulo(...)` / `cambiarModulo(...)` y los nombres en
     `Modulo` (AGENDA, WHATSAPP, TAXIS) reemplazan a `agendaActiva`, `botActivo` y `esTaxi()`.
     Las columnas viejas se siguen escribiendo (solo para poder volver atrás); el JSON no cambia
     y el panel recibe además la lista `modulos`. Cambiar el giro de un negocio ya no lo vuelve sitio de taxis.
   - **5b. Configuración en tablas del módulo (hecho).** Migración `V50__config_agenda_whatsapp`:
     `agenda_config (negocio_id, minutos_cita, horario_citas)` y
     `whatsapp_config (negocio_id, phone_number_id)`, llenadas desde `negocio`. Entidades
     `AgendaConfig` y `WhatsAppConfig` en su módulo; el núcleo pide los minutos de cita por el
     contrato `DuracionDeCita` (sin agenda: 60). Las columnas viejas se siguen escribiendo. El JSON
     público ya no trae `minutosCita` (nadie lo leía; la agenda lo da en su disponibilidad).
     **Decisión:** `modo_pedido`, `solo_mayores_edad` y `tope_adelanto` se quedan en `negocio`:
     dicen cómo vende el negocio en el catálogo del núcleo (compra, renta, cita o cotización;
     aviso de mayores de edad; los mandados de Encarguitos), no la configuración de un módulo.
   - **5c. Borrar las columnas viejas (hecho).** Migración `V51__negocio_sin_columnas_de_modulos`
     borra de `negocio` `agenda_activa`, `bot_activo`, `horario_citas`, `minutos_cita` y
     `wa_phone_number_id` (con su índice único). Antes, el 13/dic/2026, se revisó en Neon que las
     columnas y las tablas nuevas coincidieran en los 10 negocios (sin diferencias) y se creó la
     rama de respaldo `antes-5c` (se borra sola el 20/dic/2026). Se quitó la doble escritura.
6. **Schemas por módulo.** Empezar con `taxis` y `tianguis` (los más aislados). Flyway con una
   ubicación por módulo. Probar en H2 (modo PostgreSQL) y en el job `pg` del CI.
7. **Altas desde el panel (hecho).** Decisiones (13/dic/2026): el negocio nace **en pruebas**;
   el encargado se puede capturar en el mismo formulario (opcional); solo el administrador prende
   o apaga módulos. Panel: «Mis negocios → ＋ Nuevo negocio» (nombre, dirección sugerida, giro,
   tipo, WhatsApp, color, módulos y encargado) y una sección «Módulos» en el resumen del negocio.
   Backend: `POST /api/admin/negocios` y `PUT /api/admin/negocios/{slug}/modulos/{modulo}` (solo
   DUENO), servicio `AltaDeNegocios` (todo o nada: si el encargado falla, no queda el negocio),
   reglas de usuarios en `AltaDeUsuarios`, `negocio_seq` (V52, ids desde 100) y portada provisional
   `img/portada-nueva.svg`. (Mientras el frontend decidía los taxis por el giro, un negocio de
   Transporte nacía con el módulo de taxis; se quitó en el paso 8a.)
   `MigracionesTest` rompe el CI si una migración posterior a V51 hace `INSERT INTO negocio`.
8. **Frontend.** En dos partes:
   - **8a. Pantallas por módulo (hecho).** El sitio y el panel deciden las pantallas de taxis por el
     módulo `taxis` (`esTaxi(n)` lee `n.modulos`), ya no por el giro Transporte: menú del negocio,
     textos del catálogo, directorio («Taxis»), guía de ayuda, contacto, usuarios y cuentas de
     prueba. El JSON público del negocio trae `modulos`. El alta ya no prende taxis por el giro.
     Prender o apagar la agenda es solo del administrador (el encargado cambia horario y duración).
   - **8b. Carpetas por módulo (hecho).** `frontend/src/app/admin` (75 archivos en una carpeta)
     queda como el backend: raíz = armado del panel (rutas, marco, sesión, menú, API, pedidos,
     fotos); núcleo = `negocios/`, `catalogo/`, `usuarios/`, `sitio/`; módulos = `agenda/`,
     `cobros/`, `lealtad/`, `pedidos/`, `publicidad/`, `tablero/`, `taxis/`, `tianguis/`. Las
     pantallas ya cargaban por separado (`loadComponent`). `scripts/revisar-modulos.mjs` corre antes
     de cada `npm run build` y falla si un módulo usa otro o el núcleo usa un módulo (solo
     `admin.routes.ts`, `panel-layout.ts` e `inicio-panel.ts` los juntan). Ver `admin/README.md`.

Después, solo si hace falta: extraer `taxis` o `whatsapp` como servicio propio.

## Cómo se mide el avance

- Número de violaciones por regla en `archunit_store` (debe bajar en cada PR; meta: 0).
  Línea base del 11/dic/2026 (PR #47):

  | Regla | Violaciones |
  |---|---|
  | Ciclos directos entre paquetes | 1095 (los mayores: `admin ↔ catalogo` 413, `clientes ↔ pedidos` 105, `taxis ↔ pedidos` 99, `admin ↔ historial` 81, `agenda ↔ pedidos` 58) |
  | Núcleo → módulos funcionales | 124 |
  | Módulos funcionales entre sí | 309 líneas del registro |
  | Clases que usan un Resource | 22 |

  Después del paso 2 (paquetes `plataforma.*` / `modulos.*`, ciclos medidos por paquete de segundo
  nivel): ciclos 798 (las pantallas de administración del catálogo ya viven con el catálogo; los
  mayores: `plataforma.clientes ↔ modulos.pedidos` 105, `modulos.taxis ↔ modulos.pedidos` 99,
  `modulos.pedidos ↔ plataforma.catalogo` 60, `plataforma.catalogo ↔ plataforma.historial` 59,
  `modulos.agenda ↔ modulos.pedidos` 58, `plataforma.seguridad ↔ plataforma.catalogo` 85);
  núcleo → módulos 124; módulos entre sí 309 líneas; Resources 22. Regla nueva sin línea base:
  toda clase vive en `plataforma` o `modulos`.

  Después del paso 3a: ciclos **457**; núcleo → módulos **0**; módulos entre sí **290**
  dependencias (la regla 3 ahora registra cada dependencia por separado, igual que la de ciclos);
  Resources 22.

  Después del paso 3b: ciclos **260** (ya solo dentro del núcleo o de un módulo con el núcleo);
  núcleo → módulos **0**; módulos entre sí **0**; Resources **20**. Las reglas 2 y 3 quedan con
  registro vacío: cualquier dependencia nueva de ese tipo rompe el CI.

  Después del paso 4 (4a–4c): ciclos **260** (todos dentro de `plataforma`); núcleo → módulos **0**;
  módulos entre sí **0**; Resources **0**. Pruebas: 186 (20 unitarias nuevas).

  Después del paso 4d: **las cuatro reglas en 0** (ciclos medidos por paquete completo, 260 → 0).
  Todos los registros de `archunit_store` quedan vacíos: cualquier violación nueva rompe el CI.
  Pruebas: 201 (15 unitarias nuevas).

  Después del paso 5a: ArchUnit en 0; columnas de funciones en `negocio` que ya no se leen: 2
  (`agenda_activa`, `bot_activo`; se borran en 5c). Pruebas: 204.

  Después del paso 5b: ArchUnit en 0; columnas de módulos en `negocio` que ya no se leen: 5
  (se borran en 5c). Pruebas: 206.

  Después del paso 5c: ArchUnit en 0; **columnas de módulos en `negocio`: 0** (meta cumplida).
  Pruebas: 206.

  Después del paso 7: ArchUnit en 0; altas de negocios por migración prohibidas por prueba.
  Pruebas: backend 216, frontend 191.

  Después del paso 8a: ningún código decide por el giro Transporte. Pruebas: backend 218, frontend 191.

  Después del paso 8b: panel en carpetas por módulo, 0 cruces entre módulos (revisado en cada build).
- Columnas de funciones en `negocio` (meta: 0).
- Migraciones nuevas sin `INSERT INTO negocio` (regla de revisión en PR).

## Riesgos

- **Migraciones ya aplicadas:** nunca editar `V1`–`V46`; todo cambio es una migración nueva.
- **Renombre de paquete:** las clases de Panache y los `@Path` no cambian de URL; revisar
  referencias por nombre de clase en `application.properties` y en el OpenAPI.
- **Despliegue en Render:** cada paso toca `backend/`, así que redespliega; hacer merge en horario
  de poco tráfico y revisar los logs de Flyway.
