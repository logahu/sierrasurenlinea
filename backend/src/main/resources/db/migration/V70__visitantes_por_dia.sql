-- Visitantes por día y de dónde llegaron, para el tablero. Solo sumas: no hay un renglón por
-- persona ni nada que la identifique. El navegador recuerda cuándo vino y manda «hace N días».
-- Únicos del periodo que empieza en :desde = suma de total donde dias_desde > dia - :desde.
CREATE TABLE visitante_dia (
    ambito     VARCHAR(60) NOT NULL, -- slug del negocio, o '/' para todo el sitio
    dia        DATE        NOT NULL, -- hora de México
    dias_desde INTEGER     NOT NULL, -- días desde su visita anterior; 90 = primera vez, o 90 o más
    origen     VARCHAR(20) NOT NULL,
    total      BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT pk_visitante_dia PRIMARY KEY (ambito, dia, dias_desde, origen)
);
CREATE INDEX ix_visitante_dia_dia ON visitante_dia (dia);
