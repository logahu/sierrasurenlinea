-- «¿Cómo lo contactan sus clientes?»: nuevo modo de pedido INFORMES (sin carrito; WhatsApp para
-- pedir informes), para escuelas, consultorías y profesionistas. Las escuelas que ya se dieron de
-- alta como «Vende productos» pasan a solo informes.
UPDATE negocio SET modo_pedido = 'INFORMES'
WHERE tipo = 'VENTA'
  AND (modo_pedido IS NULL OR modo_pedido = 'COMPRA')
  AND id IN (SELECT negocio_id FROM negocio_modulo WHERE modulo = 'escolar' AND activo = TRUE);
