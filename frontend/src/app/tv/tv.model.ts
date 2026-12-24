/** Lo que mandan /api/pantalla/agenda/{token} y /api/pantalla/taxis/{token}. Las horas son de México, sin zona. */
export interface CitaTv { inicio: string; fin: string; cliente: string; servicio: string; confirmada: boolean; atendida: boolean }
export interface PersonaTv { nombre: string; citas: CitaTv[] }
export interface AgendaTv { negocio: string; color: string | null; ahora: string; horario: [string, string] | null; personas: PersonaTv[] }

export type EstadoViajeTv = 'SOLICITADO' | 'ASIGNADO' | 'LLEGO' | 'A_BORDO';
export interface ViajeTv {
  folio: string; estado: EstadoViajeTv; segundos: number; origen: string; destino: string;
  unidad: string | null; chofer: string | null; ofrecidoA: string | null;
}
export interface ProgramadoTv { folio: string; hora: string; origen: string; destino: string; chofer: string | null }
export interface UnidadTv { numero: string; chofer: string | null; estado: string; enViaje: string | null }
export interface LugarTv { lugar: number; unidad: string | null; chofer: string | null; ofrecido: string | null }
export interface BaseTv {
  sitio: string; color: string | null; ahora: string; turnoInicio: string; turnoFin: string;
  viajes: ViajeTv[]; programados: ProgramadoTv[]; unidades: UnidadTv[]; rol: LugarTv[] | null;
}

/** Minutos desde la medianoche: «10:30» o «2026-12-23T10:30:00» → 630. */
export function minutosDe(hora: string): number {
  const [h, m] = (hora.length > 5 ? hora.slice(11, 16) : hora).split(':').map(Number);
  return h * 60 + m;
}

/** «16:30» → «4:30 pm». */
export function horaLegible(hora: string): string {
  const t = minutosDe(hora);
  const h = Math.floor(t / 60);
  return `${h % 12 || 12}:${String(t % 60).padStart(2, '0')} ${h < 12 ? 'am' : 'pm'}`;
}

/** Hora de apertura y cierre con una hora de margen: fuera de ahí la TV casi no consulta el servidor. */
export function dentroDeHorario(ahora: string, abre: string, cierra: string): boolean {
  const t = minutosDe(ahora);
  return t >= minutosDe(abre) - 60 && t <= minutosDe(cierra) + 60;
}

const POR_COLUMNA = 5;
export interface ColumnaTv { nombre: string; pasadas: number; citas: (CitaTv & { enCurso: boolean })[]; mas: number }

/** Una columna por persona: la cita en curso y las que siguen; las que ya pasaron solo se cuentan. */
export function columnas(personas: PersonaTv[], ahora: string): ColumnaTv[] {
  return personas.map((p) => {
    const vigentes = p.citas.filter((c) => !c.atendida && c.fin > ahora);
    return {
      nombre: p.nombre,
      pasadas: p.citas.length - vigentes.length,
      citas: vigentes.slice(0, POR_COLUMNA).map((c) => ({ ...c, enCurso: c.inicio <= ahora })),
      mas: Math.max(0, vigentes.length - POR_COLUMNA),
    };
  });
}

const ORDEN: EstadoViajeTv[] = ['SOLICITADO', 'LLEGO', 'ASIGNADO', 'A_BORDO'];

/** Primero los que esperan chofer (el que lleva más, arriba); luego los demás. */
export function viajesEnOrden(viajes: ViajeTv[]): ViajeTv[] {
  return [...viajes].sort((a, b) => ORDEN.indexOf(a.estado) - ORDEN.indexOf(b.estado) || b.segundos - a.segundos);
}

/** Cómo está una unidad ahora, con su color. */
export function estadoUnidad(u: UnidadTv): { texto: string; clase: 'verde' | 'azul' | 'ambar' | 'gris' } {
  if (u.enViaje) return { texto: 'En viaje', clase: 'azul' };
  switch (u.estado) {
    case 'EN_SERVICIO': return { texto: 'Libre', clase: 'verde' };
    case 'OCUPADO': return { texto: 'Ocupado', clase: 'azul' };
    case 'COMIDA': return { texto: 'Comida', clase: 'ambar' };
    case 'PERMISO': return { texto: 'Permiso', clase: 'ambar' };
    case 'FALTA': return { texto: 'Faltó', clase: 'gris' };
    case 'TERMINO': return { texto: 'Terminó', clase: 'gris' };
    default: return { texto: 'Sin llegar', clase: 'gris' };
  }
}

/** 45 → «45 s», 200 → «3 min». */
export function lleva(segundos: number): string {
  return segundos < 60 ? `${segundos} s` : `${Math.floor(segundos / 60)} min`;
}
