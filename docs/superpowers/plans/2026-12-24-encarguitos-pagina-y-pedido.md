# Encarguitos: página y pedido (PR 1)

**Diseño:** `docs/superpowers/specs/2026-12-24-encarguitos-pagina-y-seguimiento-design.md`. Sin migración.

- [x] Backend: `NuevoPedido.cuando` (opcional, 120) se guarda en `Pedido.cuando`. Prueba en `PedidosTest`.
- [x] `encargo.ts`: `resumenEncargo()` y `cuando` en `datosDelPedido()` (fecha completa, nunca «hoy»). Pruebas en `encargo.spec.ts`.
- [x] `encargo-form`: pantalla nueva, resumen, envío sin abrir WhatsApp y confirmación. Prueba en `encargo-form.spec.ts`.
- [x] `catalogo-page` y tema: portada nueva con la franja tejida.
- [x] Panel: el detalle de los encargos en curso se ve abierto. Ayuda: textos sin WhatsApp obligatorio.

## Lo que más puede fallar (con prueba)
- El servidor rechaza el encargo: se muestra su mensaje y se conserva lo escrito.
- Sin conexión o servidor caído: no se da por enviado; se ofrece WhatsApp y revisar Mi cuenta antes de repetir.
- Doble clic en «Realizar pedido»: un solo registro.
- Un frontend viejo no manda `cuando`: el servidor lo acepta.
