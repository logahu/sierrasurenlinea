# Encarguitos con la portada de Melgarejo y el pedido de Taxis

Hugo lo pidió y aprobó el 24/dic/2026: «Actualizar el negocio encarguitos, tomando como referencia el negocio de
melgarejo y taxis». Va en dos PR.

## PR 1: página y pedido
1. Portada de Melgarejo (`PortadaNegocio`) con la franja tejida de Encarguitos.
2. Pedido en una pantalla: qué necesitas, A «dónde se recoge o se compra», B «dónde se entrega», «Ahora» o
   «A una hora» y quién paga la compra.
3. Resumen siempre a la vista: envío de la zona y, en comida, subtotal y total. En celular es una barra abajo.
4. **WhatsApp es opcional:** el pedido se registra y la página muestra el folio, con WhatsApp como botón. Ya no se
   abre solo. Se espera la respuesta del servidor; si falla, se dice y no se borra lo escrito.
5. Como el mensaje ya no llega siempre por WhatsApp, el panel abre el detalle del encargo y guarda para cuándo es.
6. Se conservan comida por persona, viaje en moto, colonias, tarifas y la cuenta obligatoria para pedir.

## PR 2: seguimiento
1. «Tu encargo» en la página: Recibido → Aceptado → En camino → Entregado, con el repartidor y botón para llamarle.
2. El cliente cancela mientras nadie lo haya aceptado.
3. El encargado asigna o cambia al repartidor.

Fuera de alcance: mapa en vivo, rol de turnos y chat.

## Formas consideradas
- **Pasar Encarguitos al módulo de taxis:** daría mapa y rol, pero un mandado no es un viaje (compras, comida, pagos).
- **Página aparte:** duplicaría comida, colonias y tarifas.
- **Rediseñar el formulario actual y reutilizar la portada (elegida):** mismas reglas y pruebas, sin migración.

## Decisiones del PR 2
- Asignar un pedido nuevo lo deja aceptado, y el cliente ya no lo puede cancelar solo.
- Se asigna a repartidores del negocio o generales. Los de prueba, solo en pedidos de prueba.
- Se puede dejar libre antes de salir; en camino solo se cambia por otro.
- El cliente ve el teléfono del repartidor mientras el encargo está en curso; al terminar ya no.
- Aceptar, asignar y cancelar usan candado en el pedido: si ocurren a la vez, gana el primero.
- Asignar repartidor funciona en todos los negocios con entrega a domicilio, porque la pantalla es la misma.
- La página pregunta cada 15 s, solo si está a la vista y hay un encargo en curso.
