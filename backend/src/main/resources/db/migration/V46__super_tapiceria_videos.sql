-- Super Tapicería: videos de YouTube y nueva colección de trabajos terminados.
-- Cualquier negocio puede tener un video de presentación (arriba de su página se repite en silencio
-- el fragmento video_inicio–video_fin, en segundos) y videos de «Así trabajamos». Se guarda solo el
-- id de YouTube; el panel acepta el enlace completo.

ALTER TABLE negocio ADD COLUMN video_presentacion VARCHAR(11);
ALTER TABLE negocio ADD COLUMN video_inicio INTEGER;
ALTER TABLE negocio ADD COLUMN video_fin INTEGER;
ALTER TABLE negocio ADD COLUMN videos_proceso VARCHAR(100);

-- Fragmento 0:21–0:31: el forro de techo del vocho terminado, sin nadie hablando.
UPDATE negocio SET video_presentacion = 'aMSvIW2byac', video_inicio = 21, video_fin = 31,
                   videos_proceso = 'JLoxk6vEe-0'
WHERE slug = 'super-tapiceria';

-- Trabajos terminados (sin foto de antes). Precio 0 = «Precio a cotizar».
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Sillón rústico en vinil naranja', 'Sillón de madera rústica con cojines retapizados en vinil naranja.', 0, NULL, 'Trabajo terminado',
        'img/super-tapiceria/sillon-rustico.webp', NULL,
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'muebles'), FALSE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Asiento de banca para camioneta', 'Banca de camioneta en vinil beige y crema con costuras verticales.', 0, NULL, 'Trabajo terminado',
        'img/super-tapiceria/banca-camioneta.webp', NULL,
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'automotriz'), FALSE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Asiento de moto con costura de diseño', 'Asiento de moto en vinil negro con costura decorativa en rojo.', 0, NULL, 'Trabajo terminado',
        'img/super-tapiceria/moto-diseno.webp', NULL,
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'motos'), TRUE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Sillón giratorio en tela estampada', 'Sillón giratorio tapizado en tela estampada.', 0, NULL, 'Trabajo terminado',
        'img/super-tapiceria/sillon-giratorio.webp', NULL,
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'muebles'), FALSE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Love seat reclinable', 'Love seat reclinable con portavasos, tapizado en vinil crema.', 0, NULL, 'Trabajo terminado',
        'img/super-tapiceria/love-seat-reclinable.webp', NULL,
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'muebles'), TRUE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Silla de comedor estilo colonial', 'Silla de madera tallada con respaldo y asiento en tela.', 0, NULL, 'Trabajo terminado',
        'img/super-tapiceria/silla-colonial.webp', NULL,
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'muebles'), FALSE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Sillón en tela roja', 'Sillón tapizado en tela roja.', 0, NULL, 'Trabajo terminado',
        'img/super-tapiceria/sillon-rojo.webp', NULL,
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'muebles'), FALSE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Sillón moderno en tela texturizada', 'Sillón de líneas modernas en tela texturizada.', 0, NULL, 'Trabajo terminado',
        'img/super-tapiceria/sillon-moderno.webp', NULL,
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'muebles'), FALSE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Cabecera y base de cama', 'Cabecera alta y base de cama tapizadas en tela.', 0, NULL, 'Trabajo terminado',
        'img/super-tapiceria/cabecera.webp', NULL,
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'muebles'), TRUE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Silla de madera con tela tipo sarape', 'Silla de madera tapizada con tela de diseño tipo sarape.', 0, NULL, 'Trabajo terminado',
        'img/super-tapiceria/silla-sarape.webp', NULL,
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'muebles'), FALSE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Sillón butaca en gamuza y tela estampada', 'Butaca en gamuza color camello con asiento y respaldo en tela estampada.', 0, NULL, 'Trabajo terminado',
        'img/super-tapiceria/butaca.webp', NULL,
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'muebles'), FALSE, TRUE);
INSERT INTO producto (id, nombre, descripcion, precio, unidad_precio, caracteristicas, imagen_url, galeria, categoria_id, destacado, disponible)
VALUES (nextval('producto_seq'), 'Love seat en tela gris', 'Love seat tapizado en tela gris claro.', 0, NULL, 'Trabajo terminado',
        'img/super-tapiceria/love-seat-gris.webp', NULL,
        (SELECT id FROM categoria WHERE negocio_id = 10 AND slug = 'muebles'), FALSE, TRUE);
