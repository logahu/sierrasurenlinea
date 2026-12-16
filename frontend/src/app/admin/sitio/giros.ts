/** Giros de la portada en el panel (solo el administrador). */

export interface GiroAdmin {
  slug: string; nombre: string; icono: string; orden: number;
  /** Negocios que lo usan, en cualquier estado, y cuáles. */
  negocios: number; nombres: string[];
}
export interface CatalogoGiros { giros: GiroAdmin[]; iconos: string[] }
export interface DatosGiro { nombre: string; icono: string; slug?: string | null }

/** «Servicios educativos» → «servicios-educativos» (igual que el backend). */
export function direccionGiro(nombre: string): string {
  return nombre.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
    .replace(/[^a-z0-9]+/g, '-').replace(/(^-|-$)/g, '').slice(0, 40).replace(/-$/, '');
}

/** El orden con un giro movido un lugar (arriba = -1, abajo = +1); igual si no se puede. */
export function moverGiro(slugs: string[], slug: string, paso: -1 | 1): string[] {
  const i = slugs.indexOf(slug);
  const j = i + paso;
  if (i < 0 || j < 0 || j >= slugs.length) return slugs;
  const nuevo = [...slugs];
  [nuevo[i], nuevo[j]] = [nuevo[j], nuevo[i]];
  return nuevo;
}
