-- Sitios de taxis: recargo nocturno. Un monto fijo por viaje dentro del horario del sitio
-- (de 22:00 a 6:00 si no lo cambia). En 0 no se cobra: así empiezan todos.
ALTER TABLE taxi_sitio ADD COLUMN nocturno_monto NUMERIC(10, 2) DEFAULT 0 NOT NULL;
ALTER TABLE taxi_sitio ADD COLUMN nocturno_inicio TIME DEFAULT '22:00:00' NOT NULL;
ALTER TABLE taxi_sitio ADD COLUMN nocturno_fin TIME DEFAULT '06:00:00' NOT NULL;

-- Lo que se sumó a este viaje (ya incluido en estimado). Se queda fijo aunque el sitio cambie su recargo.
ALTER TABLE taxi_viaje ADD COLUMN recargo NUMERIC(10, 2) DEFAULT 0 NOT NULL;
