/** Lo académico en el panel: lo que manda y recibe /api/admin/negocios/:slug/escolar/academico. */
import { ClaveNivel } from './escolar.model';

export type EstadoAsistencia = 'PRESENTE' | 'FALTA' | 'RETARDO' | 'JUSTIFICADA';

export interface Materia { id: number; nivel: ClaveNivel; grado: number; nombre: string; orden: number; activa: boolean }
export type EdicionMateria = Omit<Materia, 'id'>;

export interface Periodo { id: number; cicloId: number; nombre: string; orden: number; inicio: string; fin: string; cerrado: boolean }
export type EdicionPeriodo = Omit<Periodo, 'id' | 'cicloId'>;

export interface RenglonCalificacion { alumnoId: number; alumno: string; valor: number | null; observacion: string | null }
export interface CapturaCalificaciones {
  grupoId: number; grupo: string; materiaId: number; materia: string; periodoId: number; periodo: string;
  cerrado: boolean; numerica: boolean; alumnos: RenglonCalificacion[];
}

export interface RenglonAsistencia { alumnoId: number; alumno: string; estado: EstadoAsistencia | null; nota: string | null }
export interface PaseDeLista { grupoId: number; grupo: string; fecha: string; alumnos: RenglonAsistencia[] }

export interface Falta {
  alumnoId: number; alumno: string; grupo: string; estado: EstadoAsistencia; nota: string | null;
  tutor: string | null; telefono: string | null;
}

export interface Boleta {
  escuela: string; nivel: string; rvoe: string | null; cct: string | null; ciclo: string; alumnoId: number; alumno: string;
  curp: string; grupo: string; numerica: boolean; periodos: string[];
  materias: { materia: string; calificaciones: (number | null)[]; promedio: number | null; observaciones: (string | null)[] }[];
  promedioGeneral: number | null;
  asistencia: { asistencias: number; faltas: number; retardos: number; justificadas: number };
}

export const ESTADOS_ASISTENCIA: { clave: EstadoAsistencia; corto: string; nombre: string }[] = [
  { clave: 'PRESENTE', corto: 'A', nombre: 'Asistencia' },
  { clave: 'FALTA', corto: 'F', nombre: 'Falta' },
  { clave: 'RETARDO', corto: 'R', nombre: 'Retardo' },
  { clave: 'JUSTIFICADA', corto: 'J', nombre: 'Falta justificada' },
];

/** Menos de 6 es reprobatoria. */
export function reprobada(valor: number | null | undefined): boolean {
  return valor != null && valor < 6;
}

/** "8" → 8; "" → null; fuera de 5–10 o con más de un decimal → NaN (inválida). */
export function leerCalificacion(texto: string): number | null {
  const t = texto.trim().replace(',', '.');
  if (t === '') return null;
  const n = Number(t);
  if (Number.isNaN(n) || n < 5 || n > 10 || !/^\d{1,2}(\.\d)?$/.test(t)) return Number.NaN;
  return n;
}

/** Promedio de lo capturado, truncado a un decimal como en la boleta; null si no hay nada. */
export function promedioTruncado(valores: (number | null)[]): number | null {
  const hay = valores.filter((v): v is number => v !== null);
  return hay.length ? Math.floor(hay.reduce((t, v) => t + Math.round(v * 10), 0) / hay.length) / 10 : null;
}

/** 8 → "8.0"; null → "—". */
export function calificacionTexto(valor: number | null | undefined): string {
  return valor == null ? '—' : valor.toFixed(1);
}

/** "12 presentes · 1 falta · 2 sin pasar" para el pie del pase de lista. */
export function resumenLista(renglones: { estado: EstadoAsistencia | null }[]): string {
  const cuenta = (e: EstadoAsistencia | null) => renglones.filter((r) => r.estado === e).length;
  const partes: string[] = [];
  const p = cuenta('PRESENTE'), f = cuenta('FALTA'), r = cuenta('RETARDO'), j = cuenta('JUSTIFICADA'), s = cuenta(null);
  if (p) partes.push(`${p} ${p === 1 ? 'presente' : 'presentes'}`);
  if (f) partes.push(`${f} ${f === 1 ? 'falta' : 'faltas'}`);
  if (r) partes.push(`${r} ${r === 1 ? 'retardo' : 'retardos'}`);
  if (j) partes.push(`${j} ${j === 1 ? 'justificada' : 'justificadas'}`);
  if (s) partes.push(`${s} sin pasar`);
  return partes.join(' · ') || 'Sin alumnos';
}

/** Mensaje de WhatsApp para avisar al tutor de una falta o un retardo. */
export function avisoDeFalta(f: Falta, escuela: string, fecha: string): string {
  const saludo = f.tutor ? `Hola, ${f.tutor.split(' ')[0]}.` : 'Hola.';
  const que = f.estado === 'RETARDO' ? 'llegó tarde' : 'no asistió a clases';
  return `${saludo} Le escribimos de ${escuela}: ${f.alumno} ${que} el ${fecha}. Si hubo algún motivo, por favor avísenos. ¡Gracias!`;
}
