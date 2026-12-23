import type { Boleta } from '../admin/escolar/academico.model';
import type { EstadoDeCuenta } from '../admin/escolar/escolar.model';

/** Portal de padres: lo que ve el tutor en «Mi cuenta → Mi escuela». */

export interface Hijo {
  alumnoId: number; nombre: string; escuela: string; escuelaSlug: string; grupo: string | null;
  parentesco: string; avisosSinLeer: number;
}
export interface AvisoEscolar {
  id: number; escuela: string; titulo: string; cuerpo: string; destino: string; publicada: string;
  leida: string | null; alumnos: string[];
}
export interface MiEscuela { hijos: Hijo[]; avisos: AvisoEscolar[] }
export interface PortalHijo {
  hijo: Hijo; boleta: Boleta | null; cuenta: EstadoDeCuenta | null; avisos: AvisoEscolar[];
  /** La escuela recibe pagos en línea (Mercado Pago). */
  pagoEnLinea: boolean;
}

/** Lo que se cobra al pagar los cargos elegidos: la suma de sus saldos. */
export function totalElegido(cargos: { id: number; saldo: number }[], elegidos: ReadonlySet<number>): number {
  return Math.round(cargos.filter((g) => elegidos.has(g.id)).reduce((t, g) => t + g.saldo, 0) * 100) / 100;
}

/** «ABCD-2345» aunque lo escriban con espacios o en minúsculas; deja pasar lo que no se parece a un código. */
export function codigoLegible(texto: string): string {
  const limpio = texto.toUpperCase().replace(/[^A-Z0-9]/g, '');
  return limpio.length === 8 ? `${limpio.slice(0, 4)}-${limpio.slice(4)}` : texto.trim();
}

/** «1er trimestre», «2.º trimestre» → «1er», «2.º», para que quepan en el celular; si se confundirían, el nombre completo. */
export function periodosCortos(nombres: string[]): string[] {
  const cortos = nombres.map((n) => n.split(' ')[0]);
  return new Set(cortos).size === nombres.length ? cortos : nombres;
}

/** «2 avisos sin leer», «1 aviso sin leer» o null. */
export function sinLeer(n: number): string | null {
  return n <= 0 ? null : n === 1 ? '1 aviso sin leer' : `${n} avisos sin leer`;
}

/** Porcentaje de asistencia de los días con lista (las justificadas no cuentan en contra); null sin días. */
export function porcentajeAsistencia(a: Boleta['asistencia']): number | null {
  const dias = a.asistencias + a.faltas + a.retardos + a.justificadas;
  if (dias === 0) return null;
  return Math.round(((a.asistencias + a.retardos + a.justificadas) * 100) / dias);
}
