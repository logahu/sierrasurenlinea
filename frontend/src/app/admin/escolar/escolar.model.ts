/** Control escolar en el panel: lo que manda y recibe /api/admin/negocios/:slug/escolar. Importes en pesos. */

export type ClaveNivel = 'PREESCOLAR' | 'PRIMARIA' | 'SECUNDARIA' | 'PROFESIONAL_TECNICO' | 'BACHILLERATO';
export type Parentesco = 'MADRE' | 'PADRE' | 'TUTOR' | 'OTRO';
export type FormaPago = 'EFECTIVO' | 'TRANSFERENCIA' | 'TARJETA' | 'CHEQUE';
/** EN_LINEA: lo pagó el tutor desde el portal (Mercado Pago); no se captura en caja. */
export type FormaRecibo = FormaPago | 'EN_LINEA';
export type TipoConcepto = 'COLEGIATURA' | 'INSCRIPCION' | 'REINSCRIPCION' | 'OTRO';

export interface NivelEscolar {
  nivel: ClaveNivel; nombre: string; grados: number; configurado: boolean; activo: boolean;
  rvoe: string | null; cct: string | null;
}

export interface Ciclo { id: number; nombre: string; inicio: string; fin: string; actual: boolean }
export interface EdicionCiclo { nombre: string; inicio: string; fin: string; actual: boolean }

export interface Grupo {
  id: number; cicloId: number; nivel: ClaveNivel; grado: number; nombre: string; etiqueta: string;
  cupo: number | null; inscritos: number; activo: boolean;
}
export interface NuevoGrupo { cicloId: number; nivel: ClaveNivel; grado: number; nombre: string; cupo: number | null }

export interface AlumnoResumen {
  id: number; nombreCompleto: string; curp: string; estado: 'ACTIVO' | 'BAJA' | 'EGRESADO';
  grupoId: number | null; grupo: string | null;
  /** El tutor que paga (o el primero) y el acceso de la familia al portal. */
  tutor: string | null; portal: 'LIGADO' | 'INVITADO' | null; saldo: number; saldoVencido: number;
}
/** Los números de la escuela en el resumen del panel. */
export interface ResumenDeEscuela {
  alumnos: number; grupos: number; alumnosConAdeudo: number; vencido: number; cobradoMes: number;
  familias: number; familiasConPortal: number;
}
export interface TutorAlumno {
  id: number; nombre: string; telefono: string; correo: string | null; parentesco: Parentesco; paga: boolean;
  /** LIGADO: ya entra al portal de padres; INVITADO: tiene un código vigente. */
  portal: 'LIGADO' | 'INVITADO' | null;
}
export interface InscripcionAlumno {
  id: number; cicloId: number; ciclo: string; grupoId: number; grupo: string; estado: 'INSCRITO' | 'BAJA';
}
export interface AlumnoDetalle {
  id: number; nombre: string; apellidoPaterno: string; apellidoMaterno: string | null; curp: string;
  fechaNacimiento: string; estado: AlumnoResumen['estado']; tutores: TutorAlumno[]; inscripciones: InscripcionAlumno[];
}
export interface EdicionAlumno {
  nombre: string; apellidoPaterno: string; apellidoMaterno: string | null; curp: string; fechaNacimiento: string | null;
}
export interface EdicionTutor { nombre: string; telefono: string; correo: string | null; parentesco: Parentesco; paga: boolean }

export interface ResultadoImportacion {
  renglones: number; nuevos: number; omitidos: number; inscritos: number; conTutor: number;
  errores: { renglon: number; mensaje: string }[]; aplicado: boolean;
}

// ---------------------------------------------------------------- Cobranza

export interface ReglasCobranza { diaLimite: number; recargoMonto: number; recargoPorcentaje: number }

export interface Concepto { id: number; nombre: string; tipo: TipoConcepto; nivel: ClaveNivel | null; monto: number; activo: boolean }
export type EdicionConcepto = Omit<Concepto, 'id'>;

export interface Beca { alumnoId: number; cicloId: number; ciclo: string; porcentaje: number; motivo: string | null }

export interface Cargo {
  id: number; descripcion: string; concepto: string; tipo: TipoConcepto; periodo: string | null;
  monto: number; descuento: number; recargo: number; pagado: number; saldo: number; vence: string;
  estado: 'PENDIENTE' | 'PAGADO' | 'CANCELADO'; vencido: boolean;
}
export interface PagoEscolar {
  id: number; folio: number; monto: number; forma: FormaRecibo; referencia: string | null; fecha: string;
  estado: 'APLICADO' | 'CANCELADO'; motivoCancelacion: string | null;
  aplicado: { cargoId: number; descripcion: string; monto: number }[];
}
/** Recibo para imprimir o mandar; grupo, RVOE y CCT son los del ciclo actual. */
export interface Recibo {
  escuela: string; rvoe: string | null; cct: string | null; direccion: string | null; telefonoEscuela: string | null;
  alumnoId: number; alumno: string; grupo: string | null; tutor: string | null; telefono: string | null;
  /** Quién lo recibió; null si se pagó en línea. */
  cobro: string | null; pago: PagoEscolar;
}
/** Pago hecho por la familia en el portal. */
export interface PagoEnLinea {
  pagoId: number; folio: number; alumnoId: number; alumno: string; tutor: string | null; monto: number;
  sinAplicar: number; recibido: string; reembolsado: boolean;
}
export interface EstadoDeCuenta {
  alumnoId: number; alumno: string; saldo: number; saldoVencido: number; beca: Beca | null; cargos: Cargo[]; pagos: PagoEscolar[];
}
export interface NuevoPago { monto: number; forma: FormaPago; referencia: string | null; fecha: string | null; cargos: number[] }
export interface Adeudo {
  alumnoId: number; alumno: string; grupo: string | null; cargosVencidos: number; saldoVencido: number; saldo: number;
  tutor: string | null; telefono: string | null;
}

// ---------------------------------------------------------------- Textos y cuentas para las pantallas

export const NIVELES: { clave: ClaveNivel; nombre: string; grados: number }[] = [
  { clave: 'PREESCOLAR', nombre: 'Preescolar', grados: 3 },
  { clave: 'PRIMARIA', nombre: 'Primaria', grados: 6 },
  { clave: 'SECUNDARIA', nombre: 'Secundaria', grados: 3 },
  { clave: 'PROFESIONAL_TECNICO', nombre: 'Profesional técnico', grados: 6 },
  { clave: 'BACHILLERATO', nombre: 'Bachillerato', grados: 6 },
];

export const PARENTESCOS: { clave: Parentesco; nombre: string }[] = [
  { clave: 'MADRE', nombre: 'Madre' }, { clave: 'PADRE', nombre: 'Padre' },
  { clave: 'TUTOR', nombre: 'Tutor' }, { clave: 'OTRO', nombre: 'Otro' },
];

export const FORMAS_PAGO: { clave: FormaPago; nombre: string }[] = [
  { clave: 'EFECTIVO', nombre: 'Efectivo' }, { clave: 'TRANSFERENCIA', nombre: 'Transferencia' },
  { clave: 'TARJETA', nombre: 'Tarjeta' }, { clave: 'CHEQUE', nombre: 'Cheque' },
];

export function nombreForma(f: FormaRecibo): string {
  return f === 'EN_LINEA' ? 'En línea' : FORMAS_PAGO.find((x) => x.clave === f)?.nombre ?? f;
}

export const TIPOS_CONCEPTO: { clave: TipoConcepto; nombre: string }[] = [
  { clave: 'COLEGIATURA', nombre: 'Colegiatura' }, { clave: 'INSCRIPCION', nombre: 'Inscripción' },
  { clave: 'REINSCRIPCION', nombre: 'Reinscripción' }, { clave: 'OTRO', nombre: 'Otro' },
];

/** Encabezados que entiende la importación, en el orden de la plantilla. */
export const PLANTILLA_CSV =
  'nombre,apellido_paterno,apellido_materno,curp,nivel,grado,grupo,tutor_nombre,tutor_telefono,tutor_correo,parentesco\n'
  + 'Ana,Pérez,López,LOSE150612MOCPNSA8,PRIMARIA,3,A,María López,9511234567,,MADRE\n';

/** El valor de un recurso, o undefined mientras carga o si falló (leer value() tras un error lanza otro). */
export function valorSiHay<T>(r: { hasValue(): boolean; value(): T }): T | undefined {
  return r.hasValue() ? r.value() : undefined;
}

const PESOS = new Intl.NumberFormat('es-MX', { style: 'currency', currency: 'MXN' });

/** 1234.5 → "$1,234.50". */
export function pesos(n: number | null | undefined): string {
  return PESOS.format(n ?? 0);
}

export function nombreNivel(clave: ClaveNivel | null | undefined): string {
  return NIVELES.find((n) => n.clave === clave)?.nombre ?? 'Todos los niveles';
}

/** Grados del nivel: [1, 2, 3] para secundaria. */
export function gradosDe(clave: ClaveNivel): number[] {
  const n = NIVELES.find((x) => x.clave === clave)?.grados ?? 0;
  return Array.from({ length: n }, (_, i) => i + 1);
}

/** Mes de una fecha "2026-12-13" → "2026-12" (el periodo de la colegiatura). */
export function periodoDe(fecha: string): string {
  return fecha.slice(0, 7);
}

/** Hoy en la Ciudad de México, como "2026-12-13". */
export function hoyEnMexico(ahora = new Date()): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Mexico_City' }).format(ahora);
}

/** Lo que dice la vista previa de una importación. */
export function resumenImportacion(r: ResultadoImportacion): string {
  const partes = [`${r.nuevos} ${r.nuevos === 1 ? 'alumno nuevo' : 'alumnos nuevos'}`];
  if (r.inscritos) partes.push(`${r.inscritos} con grupo`);
  if (r.conTutor) partes.push(`${r.conTutor} con tutor`);
  if (r.omitidos) partes.push(`${r.omitidos} ya ${r.omitidos === 1 ? 'estaba' : 'estaban'}`);
  const texto = partes.join(' · ');
  if (r.errores.length && r.aplicado) {
    return `Listo: ${texto}. ${r.errores.length === 1 ? 'Falta 1 renglón' : `Faltan ${r.errores.length} renglones`} por corregir; `
      + 'corrígelos y sube otra vez el mismo archivo: los que ya se guardaron no se repiten.';
  }
  if (r.errores.length) {
    return `${r.errores.length} ${r.errores.length === 1 ? 'renglón tiene' : 'renglones tienen'} errores. Corrígelos y vuelve a subir el archivo${r.nuevos ? ', o guarda solo los correctos' : ''}. (${texto})`;
  }
  return r.aplicado ? `Listo: ${texto}.` : `Todo bien: ${texto}. Revisa y confirma para guardar.`;
}

/** "529511112233" → "951 111 2233" (los 10 dígitos de México). */
export function telefonoLegible(t: string | null | undefined): string {
  const d = (t ?? '').replace(/\D/g, '').slice(-10);
  return d.length === 10 ? `${d.slice(0, 3)} ${d.slice(3, 6)} ${d.slice(6)}` : (t ?? '');
}

/** Suma de los saldos de los cargos elegidos (para proponer el monto del pago). */
export function saldoDe(cargos: Cargo[], elegidos: ReadonlySet<number>): number {
  const total = cargos.filter((c) => elegidos.has(c.id)).reduce((s, c) => s + c.saldo, 0);
  return Math.round(total * 100) / 100;
}
