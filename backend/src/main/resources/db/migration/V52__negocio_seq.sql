-- Paso 7 del refactor: los negocios se dan de alta desde el panel, así que su id lo da una
-- secuencia (hasta ahora cada migración ponía el suyo; el más alto es 10).
CREATE SEQUENCE negocio_seq START WITH 100;
