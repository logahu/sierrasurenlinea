-- El chofer usa la app (manda la ubicación con la pantalla apagada) y Mi turno en el navegador a la vez:
-- una sesión de cada uno. sesion_id sigue siendo la del navegador.
ALTER TABLE usuario ADD COLUMN sesion_app_id VARCHAR(36);
-- Quién mandó la última ubicación: mientras la app la mande, la del navegador no la pisa.
ALTER TABLE taxi_ubicacion ADD COLUMN desde_app BOOLEAN NOT NULL DEFAULT FALSE;
