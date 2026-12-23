import { Injectable } from '@angular/core';
import { modoDe } from './carrito';
import { Negocio } from './catalogo.model';
import { CitaElegida } from './elegir-horario';

/**
 * Negocios cuya página trae la portada nueva y deja apartar la cita ahí mismo (servicio, persona,
 * día y hora), con su logo. Para sumar otro negocio de citas basta agregarlo aquí.
 */
export const PAGINAS_CON_APARTADO: Record<string, { logo: string }> = {
  'estudio-melgarejo': { logo: 'img/estudio-melgarejo-monograma.png' },
  'consultorio-dental': { logo: 'img/consultorio-dental.svg' },
};

/** Solo si además aparta horarios en línea; si se apaga su agenda, vuelve el catálogo normal. */
export function apartaEnPagina(n: Pick<Negocio, 'slug' | 'tipo' | 'modoPedido' | 'agendaActiva'> | null | undefined): boolean {
  return !!n && n.slug in PAGINAS_CON_APARTADO && !!n.agendaActiva && modoDe(n) === 'CITA';
}

/** El horario elegido por negocio, para no perderlo al ir a iniciar sesión y volver. */
@Injectable({ providedIn: 'root' })
export class CitaPendiente {
  private readonly citas = new Map<string, CitaElegida>();

  de(slug: string): CitaElegida | null {
    return this.citas.get(slug) ?? null;
  }

  guardar(slug: string, cita: CitaElegida | null): void {
    if (cita) this.citas.set(slug, cita);
    else this.citas.delete(slug);
  }
}
