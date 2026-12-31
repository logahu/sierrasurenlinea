/** Un encargo visto por quien lo pidió. */
export interface Encargo {
  id: number;
  folio: string;
  tipo: string;
  modo: 'MANDADO' | 'VIAJE' | 'COMIDA';
  estado: 'NUEVO' | 'ACEPTADO' | 'EN_CAMINO' | 'ENTREGADO' | 'CANCELADO';
  entregar: string;
  colonia: string | null;
  cuando: string | null;
  totalEstimado: number | null;
  creado: string;
  actualizado: string;
  prueba: boolean;
  /** El teléfono solo llega mientras el encargo está en curso. */
  repartidor: { nombre: string; avatar: string | null; telefono: string | null } | null;
  puedeCancelar: boolean;
}

const ORDEN: Encargo['estado'][] = ['NUEVO', 'ACEPTADO', 'EN_CAMINO', 'ENTREGADO'];

export const pasosDe = (modo: Encargo['modo']): string[] =>
  modo === 'VIAJE' ? ['Recibido', 'Aceptado', 'Va por ti', 'Terminado'] : ['Recibido', 'Aceptado', 'En camino', 'Entregado'];

/** Qué paso va (0 a 3); -1 si se canceló. */
export const avanceDe = (estado: Encargo['estado']): number => ORDEN.indexOf(estado);

export function textoEncargo(e: Pick<Encargo, 'estado' | 'modo' | 'repartidor'>): string {
  const viaje = e.modo === 'VIAJE';
  const quien = e.repartidor?.nombre;
  switch (e.estado) {
    case 'NUEVO': return viaje ? 'Buscando quién te lleve' : 'Buscando quién lleve tu encargo';
    case 'ACEPTADO': return quien ? (viaje ? `${quien} aceptó tu viaje` : `${quien} se encarga de tu pedido`) : 'Aceptado: te estamos asignando repartidor';
    case 'EN_CAMINO': return viaje ? `${quien ?? 'Tu conductor'} va por ti` : `${quien ?? 'Tu encargo'} va en camino`;
    case 'ENTREGADO': return viaje ? 'Viaje terminado. ¡Gracias!' : 'Entregado. ¡Gracias!';
    case 'CANCELADO': return viaje ? 'Tu viaje se canceló' : 'Tu encargo se canceló';
  }
}
