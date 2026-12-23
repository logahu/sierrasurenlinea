/** «Tema del sitio» en el panel: lo que responde y recibe /api/admin/tema. */
import { TemaHoy } from '../../temporadas/temporada';

export type ModoTema = 'AUTOMATICO' | 'FIJO' | 'PALETA' | 'NORMAL';

export interface TemporadaAdmin {
  slug: string;
  nombre: string;
  inicioMes: number;
  inicioDia: number;
  finMes: number;
  finDia: number;
  saludo: string;
  activa: boolean;
}

export interface PaletaAdmin {
  slug: string;
  nombre: string;
  descripcion: string;
  /** Principal, acento y fondo. */
  muestra: string[];
}

export interface PanelTema {
  modo: ModoTema;
  tema: string | null;
  temporadas: TemporadaAdmin[];
  paletas: PaletaAdmin[];
  /** Lo que el sitio muestra hoy con lo guardado. */
  hoy: TemaHoy;
}

export interface DatosTemporada {
  inicioMes: number;
  inicioDia: number;
  finMes: number;
  finDia: number;
  saludo: string;
  activa: boolean;
}

export const MESES = ['enero', 'febrero', 'marzo', 'abril', 'mayo', 'junio', 'julio', 'agosto', 'septiembre',
  'octubre', 'noviembre', 'diciembre'] as const;

/** «del 1 de diciembre al 25 de diciembre» → «1 dic – 25 dic». */
export function rangoTexto(t: Pick<TemporadaAdmin, 'inicioMes' | 'inicioDia' | 'finMes' | 'finDia'>): string {
  const f = (m: number, d: number) => `${d} ${MESES[m - 1].slice(0, 3)}`;
  return `${f(t.inicioMes, t.inicioDia)} – ${f(t.finMes, t.finDia)}`;
}

/** Días que tiene un mes (febrero con 29: cuenta en los años bisiestos). */
export function diasDelMes(mes: number): number {
  return new Date(2024, mes, 0).getDate();
}

/** Lo que verá el visitante, en palabras, para confirmar en el panel. */
export function hoyTexto(h: TemaHoy): string {
  if (h.temporada) return `Hoy el sitio muestra la temporada «${h.temporada.nombre}».`;
  if (h.paleta) return 'Hoy el sitio muestra una paleta de colores sin época.';
  return h.modo === 'AUTOMATICO'
    ? 'Hoy no hay temporada en el calendario: el sitio se ve con sus colores de siempre.'
    : 'El sitio se ve con sus colores de siempre.';
}
