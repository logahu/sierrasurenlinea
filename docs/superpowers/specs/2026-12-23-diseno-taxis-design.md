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
El rol de turnos ya existe: `2026-12-23-rol-de-turnos-design.md`. La demo todavía muestra el recargo nocturno, los viajes monitoreados y el botón SOS, que no están en la app.
