-- Sesión única del chofer: cada inicio de sesión genera un id nuevo que va dentro del token.
-- Solo vale el token del último celular donde entró; los anteriores reciben 401.
-- NULL = aún no entra con esta versión (sus tokens viejos siguen sirviendo hasta vencer).
ALTER TABLE usuario ADD COLUMN sesion_id VARCHAR(36);
