-- Reglas legales de SSL: términos aceptados con fecha y versión, permiso aparte para promociones
-- y baja de la cuenta por el propio cliente (sus datos personales se anonimizan).
ALTER TABLE cliente ADD COLUMN terminos_aceptados TIMESTAMP;
ALTER TABLE cliente ADD COLUMN terminos_version VARCHAR(20);
-- Promociones y novedades: solo con permiso expreso (nunca premarcado).
ALTER TABLE cliente ADD COLUMN acepta_promociones BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE cliente ADD COLUMN promociones_cambio TIMESTAMP;
-- Cuándo el cliente borró su cuenta desde «Mi cuenta» (null: cuenta vigente).
ALTER TABLE cliente ADD COLUMN eliminado TIMESTAMP;
