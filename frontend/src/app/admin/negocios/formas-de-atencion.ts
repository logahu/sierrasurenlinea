import { FormaAtencion } from '../admin.model';

/** «¿Cómo lo contactan sus clientes?»: decide cómo se ve y funciona la página del negocio. */
export interface OpcionAtencion {
  clave: FormaAtencion;
  nombre: string;
  /** Qué ve el cliente en su página. */
  ayuda: string;
  ejemplos: string;
}

export const FORMAS_DE_ATENCION: OpcionAtencion[] = [
  { clave: 'COMPRA', nombre: 'Compran en línea', ayuda: 'Catálogo con carrito; entrega a domicilio o recoger en el negocio.', ejemplos: 'florería, vinatería, cosméticos' },
  { clave: 'RENTA', nombre: 'Rentan para un evento', ayuda: 'Catálogo con precios por día o por evento; el carrito pide la fecha.', ejemplos: 'inflables, mobiliario, sonido' },
  { clave: 'CITA', nombre: 'Hacen cita', ayuda: 'Sus servicios se apartan con día y hora; con agenda y anticipo en línea.', ejemplos: 'dentista, estética, autos' },
  { clave: 'COTIZA', nombre: 'Piden cotización', ayuda: 'Galería de trabajos sin carrito; el cliente manda fotos por WhatsApp y le dan precio.', ejemplos: 'tapicería, talleres, herrería' },
  { clave: 'INFORMES', nombre: 'Solo informes', ayuda: 'Lo que ofrece con precios de referencia y un botón de WhatsApp; sin carrito.', ejemplos: 'escuelas, consultorías, profesionistas' },
  { clave: 'SERVICIO', nombre: 'Mandados y viajes a domicilio', ayuda: 'Formulario de mandados o viajes con tarifas por zona.', ejemplos: 'Encarguitos, taxis' },
];

/** Lo que se sugiere al elegir el giro (se puede cambiar). */
export function formaDelGiro(giro: string): FormaAtencion | null {
  switch (giro) {
    case 'educacion': return 'INFORMES';
    case 'talleres': return 'COTIZA';
    case 'fiestas': return 'RENTA';
    case 'transporte': return 'SERVICIO';
    default: return null;
  }
}

export function opcionDe(forma: FormaAtencion | null | undefined): OpcionAtencion | undefined {
  return FORMAS_DE_ATENCION.find((f) => f.clave === forma);
}
