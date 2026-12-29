import { ConfiguracionRecepcionista, PuntoRecepcionista } from '../admin.model';

export const MAX_REGLAS = 1500;

/** Cómo se explica cada punto y dónde se resuelve. */
interface Explicacion {
  titulo: string;
  ayuda: string;
  /** Segmentos después de /admin/negocios/:slug. */
  ruta?: string[];
  enlace?: string;
  /** Lo resuelve solo el administrador del sitio. */
  admin?: boolean;
}

const EXPLICACIONES: Record<PuntoRecepcionista['clave'], Explicacion> = {
  SERVICIOS: { titulo: 'Servicios que se pueden agendar', ayuda: 'De aquí toma nombres, precios y duración.', ruta: ['catalogo'], enlace: 'Ver servicios' },
  EQUIPO: { titulo: 'Alguien que atienda citas', ayuda: 'Sin personal, no hay horarios que ofrecer.', ruta: ['equipo'], enlace: 'Ver equipo' },
  HORARIOS: { titulo: 'Horarios libres en los próximos 7 días', ayuda: 'Se revisa la agenda real del negocio.', ruta: ['equipo'], enlace: 'Ver horario' },
  DIRECCION: { titulo: 'Dirección del negocio', ayuda: 'La manda al confirmar la cita.', ruta: ['datos', 'contacto'], enlace: 'Ver contacto' },
  AVISOS: { titulo: 'El encargado recibe avisos en su celular', ayuda: 'Le avisan cuando un cliente pide hablar con una persona. El encargado entra con su cuenta, abre Pedidos y activa las notificaciones.' },
  SERVIDOR_META: { titulo: 'Conexión del sitio con Meta', ayuda: 'En Render: WHATSAPP_TOKEN, WHATSAPP_APP_SECRET y WHATSAPP_VERIFY_TOKEN. Sirve para todos los negocios.', admin: true },
  SERVIDOR_IA: { titulo: 'Llave de la inteligencia artificial', ayuda: 'En Render: ANTHROPIC_API_KEY. Sirve para todos los negocios.', admin: true },
  NUMERO: { titulo: 'Número de WhatsApp conectado', ayuda: 'Se conecta más abajo, en «Número de WhatsApp».', admin: true },
  MENSAJES: { titulo: 'Ya llegó un mensaje de WhatsApp', ayuda: 'Confirma que Meta entrega los mensajes al sitio. Escribe al número para probarlo.', admin: true },
};

export type PuntoExplicado = PuntoRecepcionista & Explicacion;

/** La lista para la pantalla; al encargado no se le muestra lo que solo puede resolver el administrador. */
export function puntosExplicados(c: ConfiguracionRecepcionista, esAdmin: boolean): PuntoExplicado[] {
  return c.puntos.filter((p) => EXPLICACIONES[p.clave]).map((p) => ({ ...p, ...EXPLICACIONES[p.clave] })).filter((p) => esAdmin || !p.admin);
}

/** Lo obligatorio que falta. */
export function pendientes(c: ConfiguracionRecepcionista): number {
  return c.puntos.filter((p) => p.obligatorio && !p.listo).length;
}

/** Ejemplos para empezar; el negocio los revisa y los cambia. */
export const EJEMPLOS: { nombre: string; reglas: string }[] = [
  {
    nombre: 'Consultorio dental',
    reglas: `- Si el cliente dice que tiene dolor fuerte, hinchazón o se le rompió un diente, ofrécele el primer horario libre y además pasa el chat a una persona.
- No des diagnósticos ni recomiendes medicinas. Tampoco digas cuánto durará un tratamiento completo: eso lo dice el dentista en la consulta.
- Si preguntan el precio de un tratamiento que no está en la lista, di que se cotiza después de la valoración y ofrece agendarla.
- Si la cita es para un menor de edad, pide el nombre de la mamá, el papá o el tutor que lo acompañará.`,
  },
  {
    nombre: 'Salón o estética',
    reglas: `- Para tinte, luces o alisado, pregunta el largo del cabello y anótalo en las notas de la cita.
- Si el servicio es para un evento, pregunta la fecha y la hora del evento antes de ofrecer horarios.
- Si preguntan por promociones o paquetes que no están en la lista, pasa el chat a una persona.`,
  },
  {
    nombre: 'Pestañas y cejas',
    reglas: `- Si es su primera vez, pregunta si trae extensiones puestas y anótalo en las notas de la cita.
- Si menciona alergias, irritación o una cirugía reciente en los ojos, no agendes: pasa el chat a una persona.
- Recuérdale llegar sin maquillaje en los ojos.`,
  },
];

/** Agrega el ejemplo debajo de lo que ya había; null si no cabe. */
export function conEjemplo(actual: string, ejemplo: string): string | null {
  if (actual.includes(ejemplo)) return actual; // tocarlo dos veces no lo repite
  const r = actual.trim() ? `${actual.trim()}\n${ejemplo}` : ejemplo;
  return r.length > MAX_REGLAS ? null : r;
}
