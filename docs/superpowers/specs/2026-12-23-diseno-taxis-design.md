# Taxis con el diseño de su demo

Paso 3 del diseño aprobado en `2026-12-23-diseno-panel-y-melgarejo-design.md`. Hugo pidió seguir con Taxis el 23/dic/2026.

## Qué cambia
- **Pasajero** (`pedir-taxi`, `mi-viaje`): portada nueva; formulario con los puntos A y B, «Ahora / A una hora» y pasajeros con botones; al lado, taxis libres y tarifas por zona.
- **Base** (`taxis-page`): indicadores, viajes junto al mapa en vivo y los choferes libres, pase de lista con filtros por estado y número de unidad a la vista.
- **Chofer** (`mi-turno-page`, `viajes-chofer`): encabezado con el color del sitio y botones más grandes.
- **Demo:** se oculta lo que no existe (lista `OCULTAS`): quejas, calificaciones, colectivos, tablero, pago con tarjeta, invitado y usuarios.

## Qué no cambia
API, permisos, estados del viaje, avisos ni base de datos.

## Pendiente
El rol de turnos ya existe: `2026-12-23-rol-de-turnos-design.md`. El recargo nocturno también (abajo). La demo todavía muestra los viajes monitoreados y el botón SOS, que no están en la app.

## Recargo nocturno (23/dic/2026)
- Monto fijo en pesos por viaje, como en la demo. De 22:00 a 6:00 si el sitio no cambia el horario; puede cruzar la medianoche.
- Nace en $0 (no se cobra). Lo cambian el presidente y el administrador en «Turno»; la base no. Queda en el historial.
- Cuenta la hora del viaje: la programada o, si es para ahora, la de pedirlo. El monto se guarda en el viaje (`taxi_viaje.recargo`,
  incluido en `estimado`) y no cambia si después se cambia el recargo.
- El pasajero lo ve antes de pedir, también sin cuenta: `GET /api/negocios/{slug}/taxis/nocturno`. Migración V69.
- Los viajes programados solo se aceptan dentro del turno del sitio (6:00 a 22:00), así que de noche hoy solo aplica a los de «Ahora».
