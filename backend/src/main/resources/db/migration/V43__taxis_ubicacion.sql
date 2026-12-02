-- Sitios de taxis, fase 2: ubicación en vivo del chofer y tiempo de espera.
-- Solo se guarda la última ubicación de cada chofer (no el recorrido) y se borra cuando sale a
-- comer, pide permiso, termina su turno o deja de compartir.
CREATE TABLE taxi_ubicacion (
    chofer_id    BIGINT         NOT NULL PRIMARY KEY REFERENCES usuario (id),
    negocio_id   BIGINT         NOT NULL REFERENCES negocio (id),
    lat          NUMERIC(9, 6)  NOT NULL,
    lng          NUMERIC(9, 6)  NOT NULL,
    precision_m  INTEGER,
    rumbo        INTEGER,
    velocidad    NUMERIC(6, 2),
    actualizado  TIMESTAMP      NOT NULL
);
CREATE INDEX ix_taxi_ubicacion_sitio ON taxi_ubicacion (negocio_id);

-- El pasajero puede marcar el destino en el mapa: mejor tiempo estimado y navegación del chofer.
ALTER TABLE taxi_viaje ADD COLUMN destino_lat NUMERIC(9, 6);
ALTER TABLE taxi_viaje ADD COLUMN destino_lng NUMERIC(9, 6);
