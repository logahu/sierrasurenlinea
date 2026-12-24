# Control escolar: recibo, importación por partes y pagos en línea para Caja

Tres pendientes del plan del negocio, pedidos por Hugo el 24/dic/2026.

- **Recibo.** `GET …/cobranza/pagos/{id}/recibo` (administrador, encargado y Caja). Hoja para imprimir o guardar en PDF, y texto ya escrito
  para WhatsApp del tutor que paga. Se arma al pedirlo: no se guarda copia, y uno cancelado lo dice. No es CFDI.
  Descartado: generar el PDF en el servidor (el navegador ya lo hace, como en la boleta).
- **Importar solo los correctos.** `soloCorrectos=true` junto con `confirmar=true`. Sin pedirlo sigue siendo todo o nada. Los errores se devuelven;
  al corregir se sube el mismo archivo, porque los que ya están se omiten por CURP.
- **Pagos en línea.** `GET …/cobranza/pagos-en-linea` (administrador, encargado y Caja): los últimos 200, con reembolsados y lo que quedó sin aplicar.
  Solo se consulta; reembolsar sigue siendo del administrador y el encargado.

Sin migración.
