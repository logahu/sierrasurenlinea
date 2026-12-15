/** Personal de la escuela (maestros y caja) y los grupos a cargo de cada maestro. */
import { ClaveNivel } from './escolar.model';
import { Materia } from './academico.model';

export type RolEscolar = 'MAESTRO' | 'CAJA';

export interface AsignacionMaestro { id: number; grupoId: number; grupo: string; materiaId: number | null; materia: string }

export interface PersonaEscolar {
  id: number; nombre: string; telefono: string; rol: RolEscolar; activo: boolean; asignaciones: AsignacionMaestro[];
}

/** Un grupo que puede atender quien entra (el maestro, solo los suyos), con las materias que puede calificar. */
export interface GrupoACargo { grupoId: number; grupo: string; nivel: ClaveNivel; grado: number; todas: boolean; materias: Materia[] }

export const ROLES_ESCOLARES: { clave: RolEscolar; nombre: string; ayuda: string }[] = [
  { clave: 'MAESTRO', nombre: 'Maestro', ayuda: 'Pasa lista y captura calificaciones de sus grupos.' },
  { clave: 'CAJA', nombre: 'Caja', ayuda: 'Cobra colegiaturas y ve estados de cuenta y adeudos.' },
];

/** "Primaria 3.º A (todas)" · "Primaria 4.º A · Matemáticas". */
export function textoAsignacion(a: AsignacionMaestro): string {
  return a.materiaId === null ? `${a.grupo} · titular` : `${a.grupo} · ${a.materia}`;
}
