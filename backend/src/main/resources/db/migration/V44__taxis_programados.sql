-- Sitios de taxis, fase 3: viajes programados a una hora.
-- Un viaje PROGRAMADO espera su hora; la base puede reservarle un chofer (chofer_id + asignado_por).
-- 20 minutos antes se activa: pasa a ASIGNADO con el chofer reservado si está en servicio y libre, o
-- a SOLICITADO para que lo tome otro. 1 hora antes se le recuerda al pasajero y al chofer reservado.
ALTER TABLE taxi_viaje ADD COLUMN programado_para TIMESTAMP;
ALTER TABLE taxi_viaje ADD COLUMN recordatorio BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE taxi_viaje ADD COLUMN cancelacion_tardia BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE taxi_viaje DROP CONSTRAINT ck_taxi_viaje_estado;
ALTER TABLE taxi_viaje ADD CONSTRAINT ck_taxi_viaje_estado
    CHECK (estado IN ('PROGRAMADO', 'SOLICITADO', 'ASIGNADO', 'LLEGO', 'A_BORDO', 'TERMINADO', 'CANCELADO'));
CREATE INDEX ix_taxi_viaje_programado ON taxi_viaje (estado, programado_para);
