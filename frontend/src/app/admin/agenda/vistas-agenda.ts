import { CitaAgenda } from '../admin.model';

/** Vistas de la agenda: Día (por persona), 3 días (por día), Semana (lista) y Mes (calendario). */
export type Vista = 'dia' | 'tres' | 'semana' | 'mes';

export const VISTAS: { id: Vista; nombre: string }[] = [
  { id: 'dia', nombre: 'Día' },
  { id: 'tres', nombre: '3 días' },
  { id: 'semana', nombre: 'Semana' },
  { id: 'mes', nombre: 'Mes' },
];

const MESES = ['enero', 'febrero', 'marzo', 'abril', 'mayo', 'junio', 'julio', 'agosto', 'septiembre', 'octubre', 'noviembre', 'diciembre'];

function partes(fecha: string): [number, number, number] {
  const [a, m, d] = fecha.split('-').map(Number);
  return [a, m, d];
}

function iso(a: number, m: number, d: number): string {
  const f = new Date(a, m - 1, d);
  const p = (n: number) => String(n).padStart(2, '0');
  return `${f.getFullYear()}-${p(f.getMonth() + 1)}-${p(f.getDate())}`;
}

/** El día 1 del mes de esa fecha. */
export function inicioDeMes(fecha: string): string {
  const [a, m] = partes(fecha);
  return iso(a, m, 1);
}

/**
 * Las semanas completas (de lunes a domingo) que cubren el mes de esa fecha: 5 o 6 semanas
 * (4 solo en un febrero que empieza en lunes).
 */
export function cuadriculaDelMes(fecha: string): { desde: string; dias: number } {
  const [a, m] = partes(fecha);
  const primero = new Date(a, m - 1, 1);
  const atras = (primero.getDay() + 6) % 7; // días desde el lunes
  const enElMes = new Date(a, m, 0).getDate();
  return { desde: iso(a, m, 1 - atras), dias: Math.ceil((atras + enElMes) / 7) * 7 };
}

/** Qué días pide cada vista a partir de la fecha elegida. */
export function rangoDeVista(vista: Vista, fecha: string): { desde: string; dias: number } {
  switch (vista) {
    case 'tres':
      return { desde: fecha, dias: 3 };
    case 'semana':
      return { desde: fecha, dias: 7 };
    case 'mes':
      return cuadriculaDelMes(fecha);
    default:
      return { desde: fecha, dias: 1 };
  }
}

/** La fecha al tocar ‹ o › (paso = -1 o 1): un día, tres, una semana o un mes. */
export function moverVista(vista: Vista, fecha: string, paso: number): string {
  const [a, m, d] = partes(fecha);
  switch (vista) {
    case 'tres':
      return iso(a, m, d + 3 * paso);
    case 'semana':
      return iso(a, m, d + 7 * paso);
    case 'mes':
      return iso(a, m + paso, 1);
    default:
      return iso(a, m, d + paso);
  }
}

/** «15 – 17 de diciembre», «30 de diciembre – 1 de enero». */
export function tituloDeRango(desde: string, dias: number): string {
  const [a, m1, d1] = partes(desde);
  const [, m2, d2] = partes(iso(a, m1, d1 + dias - 1));
  return m1 === m2 ? `${d1} – ${d2} de ${MESES[m2 - 1]}` : `${d1} de ${MESES[m1 - 1]} – ${d2} de ${MESES[m2 - 1]}`;
}

/** «Diciembre 2026». */
export function tituloDeMes(fecha: string): string {
  const [a, m] = partes(fecha);
  const n = MESES[m - 1];
  return `${n.charAt(0).toUpperCase()}${n.slice(1)} ${a}`;
}

export function mismoMes(a: string, b: string): boolean {
  return a.slice(0, 7) === b.slice(0, 7);
}

/** Lugar de una cita cuando se enciman en la misma columna: carril (0…) de cuántos. */
export interface Carril {
  carril: number;
  de: number;
}

/**
 * Reparte en carriles las citas que se enciman (en la vista de 3 días, de varias personas en la
 * misma columna): cada grupo de citas encimadas se divide a lo ancho, y las que no se enciman con
 * nada ocupan toda la columna.
 */
export function carriles(citas: Pick<CitaAgenda, 'pedidoId' | 'inicio' | 'fin'>[]): Map<number, Carril> {
  const r = new Map<number, Carril>();
  const orden = [...citas].sort((x, y) => x.inicio.localeCompare(y.inicio) || y.fin.localeCompare(x.fin));
  let grupo: { id: number; carril: number }[] = [];
  let finDelGrupo = '';
  let fines: string[] = [];
  const cerrar = () => {
    const de = Math.max(1, fines.length);
    grupo.forEach((g) => r.set(g.id, { carril: g.carril, de }));
    grupo = [];
    fines = [];
  };
  for (const c of orden) {
    if (grupo.length && c.inicio >= finDelGrupo) cerrar();
    let carril = fines.findIndex((f) => f <= c.inicio);
    if (carril === -1) {
      carril = fines.length;
      fines.push(c.fin);
    } else {
      fines[carril] = c.fin;
    }
    grupo.push({ id: c.pedidoId, carril });
    finDelGrupo = grupo.length === 1 || c.fin > finDelGrupo ? c.fin : finDelGrupo;
  }
  cerrar();
  return r;
}
