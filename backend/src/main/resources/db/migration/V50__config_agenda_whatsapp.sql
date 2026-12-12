-- Paso 5b del refactor a monolito modular: la configuración de cada módulo en su propia tabla.
-- Las columnas viejas de negocio (horario_citas, minutos_cita, wa_phone_number_id) se quedan
-- una versión: el código las sigue escribiendo para poder volver atrás. Se borran en el paso 5c.

-- Agenda: cuánto dura cada bloque y el horario semanal de citas.
CREATE TABLE agenda_config (
    negocio_id    BIGINT       NOT NULL PRIMARY KEY REFERENCES negocio (id) ON DELETE CASCADE,
    minutos_cita  INTEGER      DEFAULT 60 NOT NULL,
    horario_citas VARCHAR(500)
);

INSERT INTO agenda_config (negocio_id, minutos_cita, horario_citas)
SELECT id, minutos_cita, horario_citas FROM negocio
WHERE horario_citas IS NOT NULL OR minutos_cita <> 60 OR agenda_activa = TRUE;

-- WhatsApp: el "Phone number ID" de Meta con que contesta la recepcionista. Sin renglón = sin conectar.
CREATE TABLE whatsapp_config (
    negocio_id      BIGINT      NOT NULL PRIMARY KEY REFERENCES negocio (id) ON DELETE CASCADE,
    phone_number_id VARCHAR(30) NOT NULL,
    CONSTRAINT uk_whatsapp_config_phone UNIQUE (phone_number_id)
);

INSERT INTO whatsapp_config (negocio_id, phone_number_id)
SELECT id, wa_phone_number_id FROM negocio WHERE wa_phone_number_id IS NOT NULL;
