-- Pedir taxi sin cuenta. Nace apagado: lo activa el presidente del sitio o el administrador.
ALTER TABLE taxi_sitio ADD COLUMN invitados BOOLEAN NOT NULL DEFAULT FALSE;
-- El invitado ve su viaje con una clave que solo tiene su navegador; aquí se guarda su huella (SHA-256).
ALTER TABLE taxi_viaje ADD COLUMN invitado BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE taxi_viaje ADD COLUMN invitado_hash VARCHAR(64);
ALTER TABLE taxi_viaje ADD CONSTRAINT uq_taxi_viaje_invitado UNIQUE (invitado_hash);
