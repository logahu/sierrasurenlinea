-- Recordatorio de cita por WhatsApp con botones Confirmar / Cambiar / Cancelar (módulo agenda).
-- Viene apagado: cada plantilla que se envía la cobra Meta, así que el negocio lo prende.
ALTER TABLE agenda_config ADD COLUMN recordatorios BOOLEAN DEFAULT FALSE NOT NULL;

-- Un renglón por cita: el token de su página pública (/cita/<token>) y lo que pasó con el recordatorio.
CREATE TABLE agenda_recordatorio (
    pedido_id  BIGINT      NOT NULL PRIMARY KEY REFERENCES pedido (id) ON DELETE CASCADE,
    token      VARCHAR(43) NOT NULL,
    enviado    TIMESTAMP,
    canal      VARCHAR(10),
    respuesta  VARCHAR(12),
    respondido TIMESTAMP,
    CONSTRAINT uk_agenda_recordatorio_token UNIQUE (token)
);

CREATE INDEX ix_agenda_recordatorio_enviado ON agenda_recordatorio (enviado);

-- WhatsApp: lo que trae el botón de una plantilla (payload), para entregarlo al módulo dueño del botón.
ALTER TABLE wa_mensaje ADD COLUMN payload VARCHAR(200);
