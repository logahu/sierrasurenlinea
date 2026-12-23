-- Tema del sitio: temporadas con su calendario (Navidad, Reyes…) y qué está puesto ahora.
-- El diseño de cada tema vive en el frontend (src/temporadas, src/paletas); aquí solo se
-- decide cuál se muestra y en qué fechas, para cambiarlo desde el panel sin publicar.

CREATE TABLE temporada_sitio (
    id         BIGSERIAL PRIMARY KEY,
    slug       VARCHAR(30)  NOT NULL UNIQUE,
    nombre     VARCHAR(60)  NOT NULL,
    inicio_mes SMALLINT     NOT NULL,
    inicio_dia SMALLINT     NOT NULL,
    fin_mes    SMALLINT     NOT NULL,
    fin_dia    SMALLINT     NOT NULL,
    saludo     VARCHAR(160) NOT NULL,
    activa     BOOLEAN      NOT NULL DEFAULT TRUE,
    orden      INT          NOT NULL
);

INSERT INTO temporada_sitio (slug, nombre, inicio_mes, inicio_dia, fin_mes, fin_dia, saludo, orden) VALUES
    ('navidad', 'Navidad', 12, 1, 12, 25, '¡Feliz Navidad! Que tus posadas se llenen de ponche, piñatas y familia.', 1),
    ('reyes', 'Reyes Magos', 1, 2, 1, 6, '¡Feliz Día de Reyes! Que te toque el muñequito… y los tamales del 2 de febrero.', 2);

-- Una sola fila. modo: AUTOMATICO (por calendario), FIJO (una temporada), PALETA (colores sin época) o NORMAL.
CREATE TABLE tema_sitio (
    id   BIGINT      PRIMARY KEY,
    modo VARCHAR(12) NOT NULL,
    tema VARCHAR(30)
);

INSERT INTO tema_sitio (id, modo, tema) VALUES (1, 'AUTOMATICO', NULL);
