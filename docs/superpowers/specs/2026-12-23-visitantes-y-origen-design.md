# Visitantes únicos y origen de la visita

Hugo aprobó la opción A el 23/dic/2026. Falta que confirme si va sin banner de cookies (así está hecho).

## Formas consideradas
- **A. Fecha en el navegador (elegida):** el navegador guarda su última visita y manda «hace N días». Sin identificadores y con únicos de 7, 30 y 90 días.
- **B. Huella con IP y navegador:** solo únicos por día, y confunde celulares parecidos.
- **C. Google Analytics:** usa un tercero, necesita banner y no queda en el panel.

## Reglas
- `visitante_dia` guarda sumas por ámbito (negocio o `/`), día, `dias_desde` y origen; nunca un renglón por persona.
- Únicos desde `desde`: suma de `total` donde `dias_desde > dia - desde`. Cada quien cuenta en el origen de su primera visita del periodo, así que los orígenes suman el total.
- Origen: `?de=` en el enlace, `?origen=app`, página anterior, `fbclid`; si pasó de otra página del sitio al negocio, `ssl`; si no hay dato, `directo`.
- No cuentan los probadores, quien tiene abierta la sesión del panel, los robots que se identifican ni quien activa «No contar mis visitas» en `/privacidad`. Tampoco suman páginas vistas.
- Mide navegadores, no personas.

## Partes
1. Conteo, aviso de privacidad e interruptor (V70).
2. Tablero con visitantes y orígenes.
3. «Copiar enlace para…» y código QR en el panel.
