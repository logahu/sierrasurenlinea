-- Paso 5c del refactor a monolito modular: se borran de negocio las columnas de módulos.
-- Desde V49 y V50 el código lee negocio_modulo, agenda_config y whatsapp_config; estas
-- columnas solo se escribían para poder volver atrás. Antes de esta migración se revisó en
-- Neon que no hubiera diferencias y se dejó la rama de respaldo "antes-5c".
ALTER TABLE negocio DROP CONSTRAINT uk_negocio_wa_phone_number;
ALTER TABLE negocio DROP COLUMN wa_phone_number_id;
ALTER TABLE negocio DROP COLUMN bot_activo;
ALTER TABLE negocio DROP COLUMN agenda_activa;
ALTER TABLE negocio DROP COLUMN horario_citas;
ALTER TABLE negocio DROP COLUMN minutos_cita;
