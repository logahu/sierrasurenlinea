-- Con bloques de 15 min una cita llega a 6 h = 24 bloques (Agenda.MAX_MINUTOS).
-- V35 dejó el tope en 8 y la base rechazaba los servicios largos con un error 500.
ALTER TABLE producto DROP CONSTRAINT ck_producto_bloques_cita;
ALTER TABLE producto ADD CONSTRAINT ck_producto_bloques_cita CHECK (bloques_cita BETWEEN 1 AND 24);
