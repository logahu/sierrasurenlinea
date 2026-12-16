# Panel (`/admin`)

Organizado igual que el backend (`plataforma` / `modulos`):

| Carpeta | Qué tiene |
|---|---|
| raíz | Armado del panel: rutas, marco (`panel-layout`), inicio, sesión, permisos, menú, API y modelo, servicio de pedidos y fotos |
| `negocios/` | Mis negocios, alta, resumen, módulos, datos del negocio y su menú (`negocio-tabs`) |
| `catalogo/` | Productos, categorías, fotos, comida y lista del mandado |
| `usuarios/` | Usuarios del panel y cuentas de prueba |
| `sitio/` | Colonias y envíos, historial |
| `agenda/` | Agenda, equipo y horario de citas, días sin servicio |
| `escolar/` | Control escolar: niveles, ciclos y grupos; alumnos (alta, importación CSV, tutores, inscripción); cobranza; materias, periodos, calificaciones, asistencia y boleta; personal (maestros y caja); circulares e invitaciones al portal de padres (el portal en sí, con el pago en línea de colegiaturas, está en `cuenta/escuela`). Sus pantallas del maestro y caja van en `/admin/escuela/:slug/…` |
| `cobros/` · `lealtad/` · `pedidos/` · `publicidad/` · `tablero/` · `taxis/` · `tianguis/` | Cada módulo con sus pantallas |

Reglas (las revisa `scripts/revisar-modulos.mjs` antes de cada `npm run build`):

- Un módulo no importa de otro módulo.
- El núcleo (la raíz y `negocios`, `catalogo`, `usuarios`, `sitio`) no importa módulos; solo el
  armado (`admin.routes.ts`, `panel-layout.ts`, `inicio-panel.ts`) los junta.
- Lo que comparten dos módulos va al núcleo.

Las pantallas se cargan por separado (`loadComponent` en `admin.routes.ts`); qué ve cada negocio lo
deciden sus módulos (`modulos` del negocio, ver `negocios/modulos-negocio.ts`).
