-- Paso 5a del refactor a monolito modular: qué módulos tiene prendidos cada negocio.
-- Sustituye a las banderas de la tabla negocio (agenda_activa, bot_activo) y a la regla
-- «es taxi si su giro es transporte». Las columnas viejas se quedan una versión (el código
-- las sigue escribiendo para poder volver atrás) y se borran en una migración posterior.
CREATE TABLE negocio_modulo (
    negocio_id BIGINT      NOT NULL REFERENCES negocio (id) ON DELETE CASCADE,
    modulo     VARCHAR(30) NOT NULL,
    activo     BOOLEAN     NOT NULL,
    PRIMARY KEY (negocio_id, modulo)
);

INSERT INTO negocio_modulo (negocio_id, modulo, activo)
SELECT id, 'agenda', TRUE FROM negocio WHERE agenda_activa = TRUE;

INSERT INTO negocio_modulo (negocio_id, modulo, activo)
SELECT id, 'whatsapp', TRUE FROM negocio WHERE bot_activo = TRUE;

INSERT INTO negocio_modulo (negocio_id, modulo, activo)
SELECT n.id, 'taxis', TRUE FROM negocio n JOIN giro g ON g.id = n.giro_id WHERE g.slug = 'transporte';
