/** La cita vista por el cliente con el enlace de su recordatorio (GET /api/citas/:token). */
export interface CitaPublica {
  folio: string;
  negocioNombre: string;
  negocioSlug: string;
  negocioDireccion: string | null;
  negocioWhatsapp: string | null;
  clienteNombre: string | null;
  servicios: string[];
  inicio: string;
  fin: string;
  cuando: string;
  empleadoId: number | null;
  empleadoNombre: string | null;
  situacion: 'ACTIVA' | 'CANCELADA' | 'REALIZADA' | 'PASADA';
  respuesta: 'CONFIRMADA' | 'CAMBIO' | 'CANCELADA' | null;
  /** Bloques de agenda que ocupa (para pedir horarios libres al cambiarla). */
  bloques: number;
  puedeCambiar: boolean;
}

/** Lo que se le dice al cliente arriba de su cita. */
export function titulo(c: Pick<CitaPublica, 'situacion' | 'respuesta'>): string {
  switch (c.situacion) {
    case 'CANCELADA':
      return 'Tu cita está cancelada';
    case 'REALIZADA':
      return '¡Gracias por tu visita!';
    case 'PASADA':
      return 'Esta cita ya pasó';
    default:
      return c.respuesta === 'CONFIRMADA' || c.respuesta === 'CAMBIO' ? 'Tu cita está confirmada' : '¿Nos vemos en tu cita?';
  }
}

export function primerNombre(nombre: string | null): string {
  return (nombre ?? '').trim().split(/\s+/)[0] ?? '';
}
