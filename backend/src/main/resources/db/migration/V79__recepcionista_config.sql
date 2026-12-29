-- Cómo habla la recepcionista de WhatsApp de cada negocio y sus reglas propias (se suman a las generales).
-- Aparte de whatsapp_config para poder prepararla antes de tener el número de Meta. Sin renglón: de tú y sin reglas.
CREATE TABLE recepcionista_config (
    negocio_id  BIGINT        NOT NULL PRIMARY KEY REFERENCES negocio (id) ON DELETE CASCADE,
    trato       VARCHAR(10)   DEFAULT 'TU' NOT NULL, -- TU o USTED
    reglas      VARCHAR(1500)
);
