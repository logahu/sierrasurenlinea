import { Categoria, Producto } from './catalogo.model';

/** Con más servicios que estos, la lista se agrupa por categoría. */
export const MAXIMO_SIN_AGRUPAR = 8;
/** Cuántos se ven al abrir una categoría; el resto sale con «Ver más». */
export const VISIBLES = 6;

export interface GrupoServicios { slug: string; nombre: string; desde: number; servicios: Producto[] }

/** Los servicios por categoría, en el orden del negocio y sin las categorías vacías. */
export function agrupar(servicios: Producto[], categorias: Pick<Categoria, 'slug' | 'nombre'>[]): GrupoServicios[] {
  const grupos = new Map<string, GrupoServicios>(
    categorias.map((c) => [c.slug, { slug: c.slug, nombre: c.nombre, desde: Infinity, servicios: [] }]));
  for (const p of servicios) {
    let g = grupos.get(p.categoriaSlug);
    if (!g) grupos.set(p.categoriaSlug, (g = { slug: p.categoriaSlug, nombre: p.categoriaNombre, desde: Infinity, servicios: [] }));
    g.servicios.push(p);
    g.desde = Math.min(g.desde, p.precio);
  }
  return [...grupos.values()].filter((g) => g.servicios.length);
}

const simple = (t: string) => t.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '');

/** Busca sin importar acentos ni mayúsculas, en el nombre, la descripción y la categoría. */
export function buscar(servicios: Producto[], texto: string): Producto[] {
  const palabras = simple(texto).split(/\s+/).filter(Boolean);
  if (!palabras.length) return servicios;
  return servicios.filter((p) => {
    const t = simple(`${p.nombre} ${p.descripcion ?? ''} ${p.categoriaNombre}`);
    return palabras.every((x) => t.includes(x));
  });
}

/** Los que traen foto propia. Una imagen que se repite es la de relleno (el logo) y no se muestra. */
export function conFotoPropia(servicios: Producto[]): Set<number> {
  const veces = new Map<string, number>();
  for (const p of servicios) veces.set(p.imagenUrl, (veces.get(p.imagenUrl) ?? 0) + 1);
  return new Set(servicios.filter((p) => p.imagenUrl && veces.get(p.imagenUrl) === 1).map((p) => p.id));
}

/** ¿Su página dice algo más que la lista? La duración no cuenta: se ve al elegir el horario. */
export function tieneDetalles(p: Producto, foto: boolean): boolean {
  return foto || !!p.galeria?.length || p.caracteristicas.some((c) => !c.startsWith('Duración'));
}
