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

## Listas que crecen: tabla paginada

Toda pantalla **nueva** del panel que muestre una lista que puede crecer (categorías, servicios,
registros del negocio…) usa el mismo formato que `catalogo/categorias-page.ts`, para que la página no
se alargue sin fin:

- **Tabla** con la clase `tabla-panel` (`styleUrl: '../tabla-panel.scss'`): columnas cortas, el texto
  largo (descripción) en gris debajo del nombre y las columnas secundarias con `solo-pc` en el celular.
- **10 filas por página** con `Paginacion` + `<app-paginador>` (`paginacion.ts`). La lista llega
  completa del servidor y se pagina en el navegador.
- **Editar en la fila**: el botón ✎ abre debajo un formulario con Guardar / Cancelar; solo una fila
  abierta a la vez.
  Si el formulario es grande (fotos, galería, muchos campos, como en Productos), ✎ lleva a su
  página de edición en vez de abrirse en la fila.
- **Eliminar** dentro de esa misma fila, con confirmación («¿Eliminar «X»? No se puede deshacer.»).
  Si el registro no se puede borrar (p. ej. una categoría con productos), en vez del botón se explica
  qué hacer primero; el backend también lo rechaza (409).
- **Agregar** en una ficha debajo de la tabla; al agregar, la tabla salta a la última página (o con
  un botón «+ Agregar» arriba cuando el alta tiene su propia página).
- Si hay buscador o filtros arriba, al cambiarlos la tabla vuelve a la página 1.
- Ejemplos: `catalogo/categorias-page.ts` (todo en la fila) y `catalogo/productos-page.ts` (edición en
  su página, interruptor de «A la vista» en la tabla).

