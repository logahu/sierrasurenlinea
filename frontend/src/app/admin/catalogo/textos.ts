import { TipoNegocio } from '../../catalogo/catalogo.model';
import { esTaxi } from '../../catalogo/taxi';

/** Cómo se llama el catálogo según el tipo de negocio (en Encarguitos son tarifas por zona). */
export interface TextosCatalogo {
  plural: string;
  singular: string;
  /** Sugerencias para "unidad del precio". Vacío = precio de venta normal. */
  unidades: string[];
  ayudaUnidad: string;
}

export function textosCatalogo(tipo: TipoNegocio | undefined, taxi = false, cotiza = false, informes = false): TextosCatalogo {
  if (informes) {
    // Escuelas, consultorías, profesionistas: lo que ofrecen, con precio de referencia; se piden informes.
    return {
      plural: 'Servicios',
      singular: 'servicio',
      unidades: ['por mes', 'por sesión', 'por hora', 'pago único'],
      ayudaUnidad: 'Cómo se cobra, p. ej. "por mes". Deja el precio en 0 si se da al pedir informes.',
    };
  }
  if (cotiza) {
    // Tapicería: el catálogo son trabajos con fotos de antes y después; el precio se cotiza.
    return {
      plural: 'Trabajos',
      singular: 'trabajo',
      unidades: [],
      ayudaUnidad: 'Deja el precio en 0 para que diga «Precio a cotizar». Si pones un precio, se muestra como «Desde $…».',
    };
  }
  if (taxi) {
    return {
      plural: 'Tarifas',
      singular: 'tarifa',
      unidades: ['por viaje', 'extra'],
      ayudaUnidad: '"por viaje" para cada zona; "extra" para cargos adicionales (espera, equipaje).',
    };
  }
  switch (tipo) {
    case 'SERVICIO':
      return {
        plural: 'Tarifas',
        singular: 'tarifa',
        unidades: ['por mandado', 'extra'],
        ayudaUnidad: '"por mandado" para cada zona; "extra" para cargos adicionales.',
      };
    case 'RENTA':
      return {
        plural: 'Productos',
        singular: 'producto',
        unidades: ['por día', 'por evento', 'por hora'],
        ayudaUnidad: 'Cómo se cobra la renta, p. ej. "por día".',
      };
    default:
      return {
        plural: 'Productos',
        singular: 'producto',
        unidades: [],
        ayudaUnidad: 'Déjalo vacío si es un precio de venta normal.',
      };
  }
}

/** Los textos de un negocio. Si aparta citas en línea (salón, consultorio…), lo que ofrece son servicios. */
export function textosDeNegocio(
  n: { tipo: TipoNegocio; modoPedido?: string | null; agendaActiva?: boolean; modulos?: string[] } | null | undefined,
): TextosCatalogo {
  const t = textosCatalogo(n?.tipo, esTaxi(n ?? undefined), n?.modoPedido === 'COTIZA', n?.modoPedido === 'INFORMES');
  return n?.modoPedido === 'CITA' && n.agendaActiva ? { ...t, plural: 'Servicios', singular: 'servicio' } : t;
}

/** Características: una por renglón en pantalla, lista en la API. */
export function renglones(texto: string): string[] {
  return texto
    .split('\n')
    .map((s) => s.trim())
    // Renglones de la plantilla que se quedaron sin llenar ("Año:", "Kilometraje:  km").
    .filter((s) => s.length > 0 && !/^[^:]+:\s*(km)?$/i.test(s));
}

/** Renglones sugeridos al dar de alta un producto, por negocio (slug). */
export const PLANTILLAS_CARACTERISTICAS: Record<string, string[]> = {
  autos: ['Año: ', 'Kilometraje:  km', 'Transmisión: ', 'Combustible: ', 'Motor: ', 'Color: ', 'Reparaciones: '],
  'estudio-melgarejo': ['Duración: 1 hora', 'Incluye: ', 'Incluye: '],
  'consultorio-dental': ['Duración: 30 minutos', 'Incluye: '],
  'super-tapiceria': ['Antes y después en las fotos'],
};
