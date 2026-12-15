import { ClaveNivel } from './escolar.model';

/** Portal de padres y circulares en el panel. */

export type EstadoPortal = 'LIGADO' | 'INVITADO' | null;
export type AlcanceCircular = 'ESCUELA' | 'NIVEL' | 'GRUPO' | 'ALUMNO';

export interface InvitacionPortal {
  tutorId: number; tutor: string; telefono: string; codigo: string; vence: string; enlace: string; mensaje: string;
}

export interface Circular {
  id: number; titulo: string; cuerpo: string; alcance: AlcanceCircular; nivel: ClaveNivel | null; grupoId: number | null;
  alumnoId: number | null; destino: string; autor: string | null; publicada: string; retirada: string | null;
  familias: number; conAcceso: number; leidas: number;
}
export interface LecturaCircular {
  tutorId: number; tutor: string; telefono: string; alumnos: string; conAcceso: boolean; leida: string | null;
}
export interface DetalleCircular { circular: Circular; lecturas: LecturaCircular[] }
export interface NuevaCircular {
  titulo: string; cuerpo: string; alcance: AlcanceCircular; nivel: ClaveNivel | null; grupoId: number | null; alumnoId: number | null;
}

export const ALCANCES: { clave: AlcanceCircular; nombre: string }[] = [
  { clave: 'ESCUELA', nombre: 'Toda la escuela' },
  { clave: 'NIVEL', nombre: 'Un nivel' },
  { clave: 'GRUPO', nombre: 'Un grupo' },
  { clave: 'ALUMNO', nombre: 'Un alumno' },
];

export function textoPortal(estado: EstadoPortal): string | null {
  return estado === 'LIGADO' ? 'En el portal' : estado === 'INVITADO' ? 'Invitado al portal' : null;
}

/** «Leída por 3 de 5 con portal · 8 familias», o por qué nadie la ha leído. */
export function resumenLecturas(c: Circular): string {
  if (c.familias === 0) return 'Por ahora no va a ninguna familia';
  const familias = c.familias === 1 ? '1 familia' : `${c.familias} familias`;
  if (c.conAcceso === 0) return `${familias} · ninguna entra todavía al portal`;
  return `Leída por ${c.leidas} de ${c.conAcceso} con portal · ${familias}`;
}

/** El aviso para mandar por WhatsApp a quien no ha entrado al portal o no la ha leído. */
export function circularPorWhatsApp(c: Circular, escuela: string): string {
  return `${escuela} · ${c.titulo}\n\n${c.cuerpo}`;
}

/** Revisa la circular antes de mandarla; null si está bien. */
export function revisarCircular(c: NuevaCircular): string | null {
  if (!c.titulo.trim()) return 'Escribe el título.';
  if (!c.cuerpo.trim()) return 'Escribe el aviso.';
  if (c.alcance === 'NIVEL' && !c.nivel) return 'Elige el nivel.';
  if (c.alcance === 'GRUPO' && !c.grupoId) return 'Elige el grupo.';
  if (c.alcance === 'ALUMNO' && !c.alumnoId) return 'Elige al alumno.';
  return null;
}
