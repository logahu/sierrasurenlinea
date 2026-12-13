-- Aviso de retoque (módulo agenda): cada cuántos días se invita al cliente a volver por un servicio
-- (p. ej. retoque de pestañas a los 15 días). Un servicio sin renglón no manda aviso.
CREATE TABLE agenda_retoque (
    producto_id BIGINT  NOT NULL PRIMARY KEY REFERENCES producto (id) ON DELETE CASCADE,
    dias        INTEGER NOT NULL
);

-- Por cita realizada: cuándo se mandó su aviso de retoque y qué contestó el cliente.
ALTER TABLE agenda_recordatorio ADD COLUMN retoque_enviado TIMESTAMP;
ALTER TABLE agenda_recordatorio ADD COLUMN retoque_respuesta VARCHAR(12);
