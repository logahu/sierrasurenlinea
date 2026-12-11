-- Mapa de taxis libres para el pasajero: lo activa solo el administrador, sitio por sitio.
-- Apagado al inicio; la ubicación que ve el pasajero es aproximada.
ALTER TABLE taxi_sitio ADD COLUMN mapa_pasajero BOOLEAN NOT NULL DEFAULT FALSE;
