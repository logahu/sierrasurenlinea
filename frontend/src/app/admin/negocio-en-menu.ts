import { Injectable, computed, inject, signal } from '@angular/core';
import { rxResource, toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router } from '@angular/router';
import { filter, map } from 'rxjs';
import { acentoLegible } from '../color';
import { AdminApi } from './admin.api';
import { NegocioAdmin } from './admin.model';
import { SesionService } from './sesion';

/** Negocios cuyo color casi no se distingue en el panel (negro, marfil): el acento de su marca. */
const ACENTO_DE_MARCA: Record<string, string> = { 'estudio-melgarejo': '#4f5c47' };

/** Acento del panel dentro de un negocio: siempre deja leer texto blanco encima. */
export function acentoDelPanel(n: Pick<NegocioAdmin, 'slug' | 'colorPrimario'>): string | null {
  return ACENTO_DE_MARCA[n.slug] ?? acentoLegible(n.colorPrimario);
}

/** Slug del negocio abierto: /admin/negocios/turamohoy/fotos → turamohoy. */
export function negocioDeRuta(url: string): string | null {
  const m = /^\/admin\/negocios\/([^/?#]+)/.exec(url);
  return m && m[1] !== 'nuevo' ? m[1] : null;
}

/**
 * El negocio cuyas secciones van en el menú lateral: el que está abierto o, para el encargado,
 * siempre el suyo (también en Agenda y Pedidos).
 */
@Injectable({ providedIn: 'root' })
export class NegocioEnMenu {
  private readonly api = inject(AdminApi);
  private readonly sesion = inject(SesionService);
  private readonly router = inject(Router);

  readonly url = toSignal(
    this.router.events.pipe(filter((e) => e instanceof NavigationEnd), map((e) => e.urlAfterRedirects)),
    { initialValue: this.router.url },
  );
  private readonly slug = computed(() => {
    const u = this.sesion.usuario();
    if (u?.rol === 'DUENO') return negocioDeRuta(this.url());
    return u?.rol === 'ENCARGADO' && u.negocioSlug && u.negocioSlug !== 'tianguis' ? u.negocioSlug : null;
  });
  /** Lo que ya cargó (o guardó) la pantalla del negocio: se ve al momento y no se pide dos veces. */
  private readonly conocidos = signal<Record<string, NegocioAdmin>>({});
  private readonly pedido = rxResource({
    params: () => {
      const s = this.slug();
      return s && !this.conocidos()[s] ? s : undefined;
    },
    stream: ({ params }) => this.api.negocio(params),
  });

  readonly actual = computed<NegocioAdmin | null>(() => {
    const s = this.slug();
    if (!s) return null;
    const cargado = this.pedido.hasValue() ? this.pedido.value() : undefined;
    return this.conocidos()[s] ?? (cargado?.slug === s ? cargado : null);
  });
  readonly acento = computed(() => {
    const n = this.actual();
    return n ? acentoDelPanel(n) : null;
  });

  conocer(n: NegocioAdmin): void {
    this.conocidos.update((c) => (c[n.slug] === n ? c : { ...c, [n.slug]: n }));
  }
}
