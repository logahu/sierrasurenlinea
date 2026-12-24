# Chofer «Ocupado»: plan

Diseño: `../specs/2026-12-24-chofer-ocupado-design.md`

- [x] Servidor: V72, `OCUPADO` en `Asistencia`, `PUT /api/chofer/ocupado` (motivo), `MiTurno.proximoProgramado`, ubicación permitida.
- [x] Servidor: `OcupadosOlvidados.revisar(Instant)` avisa a los 20 y 45 min, una sola vez.
- [x] Pruebas: marcar y liberar, motivo, rol al final, mapa del pasajero, base, viaje en curso, programado que pasa a otro, avisos.
- [x] Pantallas: Mi turno (botón, motivo, recordatorio, advertencia), panel de la base (indicador, filtro, mapa) y TV.
- [x] App Android del chofer: textos y seguir compartiendo la ubicación.
