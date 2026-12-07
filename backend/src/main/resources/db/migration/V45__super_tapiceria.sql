-- Nuevo negocio: Super Tapicería (tapicería automotriz, de motos y de muebles).
-- Se pide por COTIZACIÓN: no hay carrito. La página muestra sus trabajos con fotos de antes y
-- después, y el cliente pide precio por WhatsApp mandando fotos de su asiento o mueble.
-- El dueño (o su encargado) agrega más trabajos y fotos desde el panel, como cualquier producto.
-- Nace en PRUEBAS: solo lo ven los probadores hasta que se publique desde el panel.

-- Giro nuevo para talleres y oficios (tapicería, herrería, carpintería…).
INSERT INTO giro (slug, nombre, icono, orden) VALUES ('talleres', 'Talleres y oficios', 'herramienta', 10);

-- Igual que Estudio Melgarejo: pin del local, enlace al perfil de Google Maps (reseñas) y referencias.
-- El enlace para dejar reseña se pega desde el panel cuando el Perfil de Negocio lo dé.
INSERT INTO negocio (id, slug, nombre, eslogan, descripcion, tipo, color_primario, portada_url, whatsapp, telefono,
                     direccion, horario, solo_mayores_edad, orden, modo_pedido, estado, atencion_en_local, visible_app,
                     giro_id, referencias, lat, lng, google_maps_url)
VALUES (10, 'super-tapiceria', 'Super Tapicería', 'Tapicería que renueva tu auto, tu moto y tus muebles',
        'Tapizamos asientos de autos, camionetas y camiones, asientos de moto y de bicicleta, forramos volantes y renovamos salas, sillas y sillones. Mándanos fotos por WhatsApp y te cotizamos.',
        'VENTA', '#0a7482', 'img/super-tapiceria/logo.webp', '5219516537941', '951 653 7941',
        'Privada Deportiva s/n', 'Lun a sáb, 8:00 a 19:00', FALSE, 10, 'COTIZA', 'PRUEBAS', TRUE, TRUE,
        (SELECT id FROM giro WHERE slug = 'talleres'), 'A la altura de Luz Estela',
        16.348384, -96.600806, 'https://maps.google.com/?cid=16833293601075902608');

INSERT INTO categoria (id, negocio_id, slug, nombre, descripcion, orden)
VALUES (nextval('categoria_seq'), 10, 'automotriz', 'Autos y camionetas', 'Asientos, bancas y volantes', 1);
INSERT INTO categoria (id, negocio_id, slug, nombre, descripcion, orden)
VALUES (nextval('categoria_seq'), 10, 'motos', 'Motos y bicicletas', 'Asientos de moto y de bicicleta', 2);
INSERT INTO categoria (id, negocio_id, slug, nombre, descripcion, orden)
VALUES (nextval('categoria_seq'), 10, 'muebles', 'Muebles', 'Salas, sillones y sillas', 3);

-- Trabajos realizados. Precio 0 = «Precio a cotizar». La foto principal es el después; la galería
-- trae el antes y la comparación lado a lado.
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Asiento de camioneta', 'Banca de camioneta que llegó rota y desgastada; quedó en vinil café y crema con costuras decorativas.',
        0, NULL, 'Antes y después en las fotos|Diseño a dos colores',
        'img/super-tapiceria/camioneta.webp', 'img/super-tapiceria/camioneta-antes.webp|img/super-tapiceria/camioneta-comparativa.webp',
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'automotriz'), TRUE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Asiento de banca para vehículo', 'Banca trasera con tela manchada y gastada; retapizada en tela gris de dos tonos.',
        0, NULL, 'Antes y después en las fotos',
        'img/super-tapiceria/banca-vehiculo.webp', 'img/super-tapiceria/banca-vehiculo-antes.webp|img/super-tapiceria/banca-vehiculo-comparativa.webp',
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'automotriz'), FALSE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Asiento tipo banca', 'Cojín de banca agrietado; quedó en vinil café con franja beige y costura de contraste.',
        0, NULL, 'Antes y después en las fotos',
        'img/super-tapiceria/banca.webp', 'img/super-tapiceria/banca-antes.webp|img/super-tapiceria/banca-comparativa.webp',
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'automotriz'), FALSE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Forro de volante', 'Volante desgastado forrado en piel cosida a mano.',
        0, NULL, 'Antes y después en las fotos|Cosido a mano',
        'img/super-tapiceria/volante.webp', 'img/super-tapiceria/volante-antes.webp|img/super-tapiceria/volante-comparativa.webp',
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'automotriz'), FALSE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Asiento de motocicleta en vino', 'Asiento con la vestidura rota y el hule espuma expuesto; quedó en vinil color vino.',
        0, NULL, 'Antes y después en las fotos',
        'img/super-tapiceria/moto-vino.webp', 'img/super-tapiceria/moto-vino-antes.webp|img/super-tapiceria/moto-vino-comparativa.webp',
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'motos'), TRUE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Asiento de motocicleta en negro', 'Asiento con rasgaduras por todos lados; retapizado en vinil negro.',
        0, NULL, 'Antes y después en las fotos',
        'img/super-tapiceria/moto-negro.webp', 'img/super-tapiceria/moto-negro-antes.webp|img/super-tapiceria/moto-negro-comparativa.webp',
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'motos'), FALSE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Asiento de bicicleta', 'Asiento sin forro y con la base rota; quedó como nuevo.',
        0, NULL, 'Antes y después en las fotos',
        'img/super-tapiceria/bicicleta.webp', 'img/super-tapiceria/bicicleta-antes.webp|img/super-tapiceria/bicicleta-comparativa.webp',
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'motos'), FALSE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Sillón tapizado en terciopelo', 'Sillón de respaldo alto tapizado en terciopelo.',
        0, NULL, 'Trabajo terminado',
        'img/super-tapiceria/sillon.webp', NULL,
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'muebles'), TRUE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Silla de oficina', 'Respaldo y asiento con la vestidura pelada; retapizados en vinil negro.',
        0, NULL, 'Antes y después en las fotos',
        'img/super-tapiceria/silla-oficina.webp', 'img/super-tapiceria/silla-oficina-antes.webp|img/super-tapiceria/silla-oficina-comparativa.webp',
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'muebles'), FALSE, TRUE);
