-- Giro Transporte: cada sitio de taxis de Miahuatlán es un negocio propio («Sitio Azteca»,
-- «Sitio Libertad»…), con su color, su presidente (encargado en el panel) y sus tarifas.
-- Empieza Sitio Azteca (naranja). Nace en PRUEBAS y fuera de la app de Google Play: solo lo ven
-- los probadores hasta que se publique desde el panel.
-- Las tarifas por zona son DE EJEMPLO: se reemplazan desde el panel con las del sitio.

INSERT INTO giro (slug, nombre, icono, orden) VALUES ('transporte', 'Transporte', 'taxi', 9);

INSERT INTO negocio (id, slug, nombre, eslogan, descripcion, tipo, color_primario, portada_url, whatsapp, telefono,
                     direccion, horario, solo_mayores_edad, orden, modo_pedido, estado, atencion_en_local, visible_app,
                     giro_id)
VALUES (9, 'sitio-azteca', 'Sitio Azteca', 'Taxis naranjas en Miahuatlán',
        'Pide tu taxi del Sitio Azteca por WhatsApp o por teléfono. Viajes por el Centro, las colonias y las comunidades cercanas.',
        'SERVICIO', '#e8590c', 'img/sitio-azteca.svg', '5219510000000', NULL,
        NULL, 'Todos los días', FALSE, 9, NULL, 'PRUEBAS', TRUE, FALSE,
        (SELECT id FROM giro WHERE slug = 'transporte'));

INSERT INTO categoria (id, negocio_id, slug, nombre, descripcion, orden)
VALUES (nextval('categoria_seq'), 9, 'tarifas', 'Tarifas por zona', 'Precio del viaje según a dónde vas', 1);

INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Centro', 'Viajes dentro del centro de Miahuatlán.', 40.00, 'por viaje',
        'Precio de ejemplo', 'img/sitio-azteca.svg', (SELECT id FROM categoria WHERE negocio_id = 9 AND slug = 'tarifas'), FALSE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Colonias', 'Del centro a las colonias y barrios, o entre colonias.', 50.00, 'por viaje',
        'Precio de ejemplo', 'img/sitio-azteca.svg', (SELECT id FROM categoria WHERE negocio_id = 9 AND slug = 'tarifas'), FALSE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Agencias y comunidades cercanas', 'Fuera de la cabecera municipal; se confirma el precio al pedir.', 130.00, 'por viaje',
        'Precio de ejemplo|Sujeto a confirmación', 'img/sitio-azteca.svg', (SELECT id FROM categoria WHERE negocio_id = 9 AND slug = 'tarifas'), FALSE, TRUE);
