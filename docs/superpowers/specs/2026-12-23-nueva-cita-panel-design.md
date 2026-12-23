# Nueva cita desde el panel

**Fecha:** 2026-12-23 · **Estado:** aprobado por Hugo · **Rama:** `feat/agenda-nueva-cita`

Primer PR del plan Básico para consultorios (siguen: pantalla para la TV y códigos QR). Sirve a
cualquier negocio con agenda.

## Por qué

Quien llama por teléfono o llega al local no pasa por el sitio. Si esa cita no se captura, su hora sigue
apareciendo libre en línea y otro cliente la puede apartar.

## Qué hace

- En la Agenda, el encargado (o el administrador) toca **＋ Nueva cita**: elige servicios, con quién
  (o cualquiera), día y una hora libre, y captura nombre, teléfono y notas.
- La cita queda **confirmada** (`ACEPTADO`): la está dando el propio negocio.
- El cliente **no necesita cuenta** y no se le crea una: `pedido.cliente` queda vacío. Si ya tiene cuenta
  con ese teléfono, la lealtad la encuentra como hasta ahora.
- Se avisa solo a quien atiende, si no es quien la capturó.
- El empleado no puede crear citas; solo ve su agenda.

## Fuera de alcance

Citas a más de 30 días, en horas ya empezadas o encimadas (mismas reglas que en línea), citas repetidas y
anticipos. No cambia el diseño de la agenda: eso va en el rediseño de Melgarejo.

## Enfoques

1. **Clase y recurso propios que reutilizan `Agenda` (elegido).** Mismas reglas y la misma llave única que
   las citas en línea, sin tocar `AdminAgendaResource`.
2. Usar `CitasRecepcion.reservar`: registra una cuenta de cliente y exige aceptar la privacidad en el chat.
3. Usar `/api/pedidos/carrito`: exige la sesión de un cliente.

## Cambios

- Backend: `CitasDelPanel` y `NuevaCitaResource` (`/api/admin/nueva-cita/{slug}`: `GET servicios`,
  `GET horarios`, `POST`). `Pedido.PANEL` como origen. **Sin migración.**
- Frontend: `admin/agenda/nueva-cita.ts` y su API; en `agenda-page.ts`, solo el botón y el componente.
- Pruebas: `NuevaCitaTest` y `nueva-cita.spec.ts`.
