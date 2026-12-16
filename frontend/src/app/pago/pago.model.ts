/** Un cobro visto por el cliente (/api/pagos/:token). */
export interface PagoPublico {
  /** COBRO: lo pidió otro módulo (p. ej. una colegiatura desde el portal de padres). */
  tipo: 'ANTICIPO' | 'TRATAMIENTO' | 'COBRO';
  concepto: string;
  monto: number;
  estado: 'PENDIENTE' | 'APROBADO' | 'VENCIDO' | 'CANCELADO' | 'REEMBOLSADO';
  /** Último estado según Mercado Pago (pending, rejected…). */
  mpEstado: string | null;
  forma: string | null;
  cuotas: number | null;
  tarde: boolean;
  vence: string;
  pagado: string | null;
  /** Anticipo: el horario de la cita. */
  cita: string | null;
  folio: string | null;
  /** Primer nombre del cliente. */
  cliente: string;
  politica: string | null;
  /** Ruta del sitio para volver al terminar (cobros de otros módulos). */
  regreso: string | null;
  opciones: { cuotas: number; titulo: string; detalle: string }[];
  negocio: { nombre: string; slug: string; whatsapp: string; colorPrimario: string | null };
  /** Desarrollo: los pagos se simulan aquí mismo. */
  simulado: boolean;
}

/** Minutos:segundos que faltan, o null si ya venció. */
export function restante(vence: string, ahora: number): string | null {
  const s = Math.floor((Date.parse(vence) - ahora) / 1000);
  if (s <= 0) return null;
  const h = Math.floor(s / 3600);
  if (h >= 1) return `${h} h ${Math.floor((s % 3600) / 60)} min`;
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')} min`;
}
