/** Programa de lealtad: cada negocio lo activa; los puntos y sellos valen solo en ese negocio. */

export interface SaldoLealtad {
  puntos: number;
  sellos: number;
  sellosMeta: number;
  /** Servicios gratis ya ganados (sellos ÷ meta). */
  gratisDisponibles: number;
  /** Servicios que faltan para el siguiente gratis. */
  sellosParaElSiguiente: number;
}

export interface ConfiguracionLealtad {
  activo: boolean;
  sellosActivo: boolean;
  sellosMeta: number;
  /** Lo más que cubre el servicio gratis (null = completo). */
  gratisTope: number | null;
  puntosActivo: boolean;
  pesosPorPunto: number;
  terminos: string | null;
  /** Clientes con tarjeta en el negocio. */
  clientes: number;
  canjesPendientes: number;
}

export type EdicionLealtad = Omit<ConfiguracionLealtad, 'clientes' | 'canjesPendientes'>;

export interface Recompensa {
  id: number;
  nombre: string;
  descripcion: string | null;
  puntos: number;
  /** null = sin límite. */
  existencias: number | null;
  fotoUrl: string | null;
  activa: boolean;
  orden: number;
}

export type EdicionRecompensa = Omit<Recompensa, 'id'>;

export type TipoMovimiento = 'PUNTOS' | 'SELLO' | 'CANJE' | 'GRATIS' | 'AJUSTE';
export type EstadoMovimiento = 'APLICADO' | 'PENDIENTE' | 'ENTREGADO' | 'CANCELADO';

export interface MovimientoLealtad {
  id: number;
  tipo: TipoMovimiento;
  puntos: number;
  sellos: number;
  estado: EstadoMovimiento;
  detalle: string | null;
  clienteNombre: string;
  clienteTelefono: string;
  recompensa: string | null;
  folio: string | null;
  creado: string;
}

export interface TarjetaPanel {
  clienteId: number;
  nombre: string;
  telefono: string;
  saldo: SaldoLealtad;
  movimientos: MovimientoLealtad[];
}

export interface Premio {
  id: number;
  nombre: string;
  descripcion: string | null;
  puntos: number;
  fotoUrl: string | null;
  agotado: boolean;
}

export interface ProgramaLealtad {
  negocioSlug: string;
  negocioNombre: string;
  activo: boolean;
  sellosActivo: boolean;
  sellosMeta: number;
  gratisTope: number | null;
  puntosActivo: boolean;
  pesosPorPunto: number;
  terminos: string | null;
  premios: Premio[];
}

export interface TarjetaCliente {
  programa: ProgramaLealtad;
  saldo: SaldoLealtad;
  movimientos: MovimientoLealtad[];
}

export interface ResumenTarjeta {
  negocioSlug: string;
  negocioNombre: string;
  activo: boolean;
  saldo: SaldoLealtad;
}

/** Cómo se explica un movimiento al cliente o al encargado. */
export function textoMovimiento(m: Pick<MovimientoLealtad, 'tipo' | 'puntos' | 'sellos' | 'estado' | 'recompensa' | 'detalle'>): string {
  switch (m.tipo) {
    case 'SELLO':
      return `+${m.sellos} sello`;
    case 'PUNTOS':
      return `+${m.puntos} puntos`;
    case 'GRATIS':
      return 'Servicio gratis';
    case 'CANJE': {
      const estado = m.estado === 'PENDIENTE' ? ' · por entregar' : m.estado === 'CANCELADO' ? ' · cancelado (puntos devueltos)' : ' · entregado';
      return `${m.recompensa ?? 'Premio'} (${m.puntos} puntos)${estado}`;
    }
    default: {
      const partes = [m.puntos ? `${m.puntos > 0 ? '+' : ''}${m.puntos} puntos` : '', m.sellos ? `${m.sellos > 0 ? '+' : ''}${m.sellos} sellos` : '']
        .filter(Boolean).join(', ');
      return `Ajuste: ${partes}`;
    }
  }
}

/** Casillas de la tarjeta de sellos: cuántas llenas de la meta. */
export function casillas(saldo: SaldoLealtad): boolean[] {
  const llenas = saldo.sellos >= saldo.sellosMeta && saldo.gratisDisponibles > 0 ? saldo.sellosMeta : saldo.sellos % saldo.sellosMeta;
  return Array.from({ length: saldo.sellosMeta }, (_, i) => i < llenas);
}
