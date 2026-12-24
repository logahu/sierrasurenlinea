-- Sitios de taxis: el chofer está OCUPADO con pasaje de la calle o de una llamada. Sale con REGRESO.
ALTER TABLE taxi_asistencia DROP CONSTRAINT ck_taxi_asistencia_tipo;
ALTER TABLE taxi_asistencia ADD CONSTRAINT ck_taxi_asistencia_tipo
    CHECK (tipo IN ('LLEGADA', 'FALTA', 'COMIDA', 'PERMISO', 'OCUPADO', 'REGRESO', 'SALIDA'));
-- Avisos ya enviados por seguir ocupado: 0 ninguno, 1 al chofer, 2 también a la base.
ALTER TABLE taxi_asistencia ADD COLUMN avisos INTEGER DEFAULT 0 NOT NULL;
