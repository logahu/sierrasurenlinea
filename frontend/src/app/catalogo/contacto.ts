import { Negocio, Producto } from './catalogo.model';

const formatoPesos = new Intl.NumberFormat('es-MX', {
  style: 'currency',
  currency: 'MXN',
  maximumFractionDigits: 2,
  minimumFractionDigits: 0,
});
const formatoCentavos = new Intl.NumberFormat('es-MX', { style: 'currency', currency: 'MXN', minimumFractionDigits: 2 });

/** Precio legible con su unidad: "$650 por día" o "$450". */
export function precioConUnidad(p: Pick<Producto, 'precio' | 'unidadPrecio'>): string {
  // Enteros sin decimales ($450); con centavos, siempre dos ($520.50).
  const precio = Number.isInteger(p.precio) ? formatoPesos.format(p.precio) : formatoCentavos.format(p.precio);
  return p.unidadPrecio ? `${precio} ${p.unidadPrecio}` : precio;
}

/** Enlace wa.me con el mensaje prellenado. El número debe ir con lada internacional. */
export function enlaceWhatsapp(numero: string, mensaje: string): string {
  const soloDigitos = numero.replace(/\D/g, '');
  return `https://wa.me/${soloDigitos}?text=${encodeURIComponent(mensaje)}`;
}

/** Mensaje inicial para preguntar por un producto, distinto si es renta o venta. */
export function mensajeProducto(negocio: Pick<Negocio, 'tipo'> & Partial<Pick<Negocio, 'modoPedido'>>, p: Producto): string {
  const precio = precioConUnidad(p);
  if (esInformes(negocio)) return `Hola, quiero informes sobre "${p.nombre}" que vi en Sierra Sur en Línea.`;
  return negocio.tipo === 'RENTA'
    ? `Hola, quiero rentar "${p.nombre}" (${precio}). ¿Qué fechas tienen disponibles?`
    : `Hola, me interesa "${p.nombre}" (${precio}) que vi en Sierra Sur en Línea. ¿Está disponible?`;
}

/** Mensaje para el botón general del negocio (en los de cotización, ya pide precio). */
export function mensajeNegocio(negocio: Pick<Negocio, 'nombre'> & Partial<Pick<Negocio, 'modoPedido'>>): string {
  if (esCotizacion(negocio)) return mensajeCotizacion(negocio);
  return `Hola, vi ${negocio.nombre} en Sierra Sur en Línea y quiero más información.`;
}

/** Solo informes (escuelas, consultorías): lo que ofrecen, sin carrito; se pregunta por WhatsApp. */
export function esInformes(n: Partial<Pick<Negocio, 'modoPedido'>> | null | undefined): boolean {
  return n?.modoPedido === 'INFORMES';
}

/** Negocios que no venden con carrito: muestran sus trabajos y cotizan por WhatsApp (tapicería). */
export function esCotizacion(n: Partial<Pick<Negocio, 'modoPedido'>> | null | undefined): boolean {
  return n?.modoPedido === 'COTIZA';
}

/** Precio de un trabajo en un negocio de cotización: 0 = «Precio a cotizar»; si no, «Desde $X». */
export function precioCotizacion(p: Pick<Producto, 'precio' | 'unidadPrecio'>): string {
  return p.precio > 0 ? `Desde ${precioConUnidad(p)}` : 'Precio a cotizar';
}

/**
 * Mensaje para pedir cotización por WhatsApp. Las fotos no viajan en el enlace: el mensaje
 * le recuerda al cliente mandarlas en el chat.
 */
export function mensajeCotizacion(negocio: Pick<Negocio, 'nombre'>, p?: Pick<Producto, 'nombre'> | null): string {
  const que = p ? ` un trabajo como «${p.nombre}»` : ' un trabajo de tapicería';
  return `Hola ${negocio.nombre}, los vi en Sierra Sur en Línea. Quiero cotizar${que}. Les mando fotos de lo que quiero arreglar.`;
}

/** Enlace tel: a partir de un teléfono escrito con espacios o guiones. */
export function enlaceTelefono(telefono: string): string {
  return `tel:${telefono.replace(/[^\d+]/g, '')}`;
}
