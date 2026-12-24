# Chofer «Ocupado» en los sitios de taxis

Hugo lo pidió y aprobó el 24/dic/2026. El taxi levanta pasaje en la calle o por teléfono y seguía saliendo como libre:
se le ofrecían viajes, el pasajero lo veía disponible y con rol perdía su lugar por no contestar.

## Reglas
1. El chofer se marca **Ocupado** con un toque en Mi turno y vuelve con **Ya quedé libre**. La base también puede hacerlo.
2. El motivo («Me hizo la parada» o «Me llamaron») es opcional y se elige después de marcarse.
3. Ocupado no recibe viajes, no cuenta como libre ni sale en el mapa del pasajero. La base sí ve su ubicación y su estado,
   también en la TV.
4. Con rol de turnos, al quedar libre va **al final** (opción 1, elegida por Hugo).
5. Nunca se libera solo. A los 20 min se le pregunta «¿Sigues ocupado?»; a los 45 min se avisa a la base. Una vez cada uno.
6. Con un viaje de la plataforma en curso no se puede marcar: ya cuenta como ocupado.
7. Si tiene un viaje programado en los próximos 60 min, se le advierte. Si sigue ocupado cuando toca asignarlo
   (20 min antes), pasa a otro chofer, como ya pasaba con quien no estaba libre.
8. Hora, duración y motivo quedan en el historial. La base ve cuántos servicios por fuera de la app lleva el sitio hoy.

Fuera de alcance: destino y cobro de esos servicios.

## Cómo funciona
`OCUPADO` es un movimiento más de `taxi_asistencia`; se sale con `REGRESO`. Todo lo que pregunta por `EN_SERVICIO`
(viajes, rol, mapa del pasajero) lo deja fuera sin cambios. `OcupadosOlvidados` revisa cada minuto y anota en
`taxi_asistencia.avisos` cuáles ya mandó. Migración V72.

## Formas consideradas
- **Un viaje «de calle»** en `taxi_viaje`: obliga a inventar pasajero y pedido, y ensucia los reportes.
- **Una bandera aparte en el chofer:** dos fuentes para saber si está libre; un olvido lo ofrece con pasaje a bordo.
- **Un estado más del pase de lista (elegida):** reutiliza historial, permisos y rol.
