import {
  Component,
  DestroyRef,
  ElementRef,
  afterNextRender,
  computed,
  inject,
  input,
  signal,
  viewChild,
} from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive } from '@angular/router';
import { filter } from 'rxjs';
import { acentoLegible } from '../color';
import { visiblesAqui } from '../modo-app';
import { Negocio } from './catalogo.model';
import { iniciales } from './directorio';

/** Patrocinados primero; el resto conserva el orden en que llegan del servidor. */
export function ordenCarrusel<T extends Pick<Negocio, 'patrocinado'>>(negocios: T[]): T[] {
  return [...negocios].sort((a, b) => Number(!!b.patrocinado) - Number(!!a.patrocinado));
}

/**
 * Carrusel de negocios bajo la barra del sitio: una ficha por negocio con su foto (o sus
 * iniciales) y su nombre. En el celular se desliza con el dedo; en la computadora salen
 * flechas solo si hay más fichas de las que caben. No avanza solo: así no se mueve la ficha
 * que el visitante iba a tocar. La ficha del negocio que se está viendo queda centrada.
 */
@Component({
  selector: 'app-carrusel-negocios',
  imports: [RouterLink, RouterLinkActive],
  template: `
    <nav class="carrusel" aria-label="Negocios" [class.hay-antes]="hayAntes()" [class.hay-despues]="hayDespues()">
      @if (hayAntes()) {
        <button type="button" class="flecha antes" aria-label="Ver negocios anteriores" (click)="mover(-1)">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M15 5l-7 7 7 7" /></svg>
        </button>
      }
      <ul #pista class="pista" (scroll)="medir()">
        @for (f of fichas(); track f.n.id) {
          <li>
            <a class="ficha" [routerLink]="['/', f.n.slug]" routerLinkActive="activo" ariaCurrentWhenActive="page"
               [style.--acento]="f.acento">
              <span class="foto" aria-hidden="true">
                @if (f.n.portadaUrl) {
                  <img [src]="f.n.portadaUrl" alt="" width="28" height="28" loading="lazy" />
                } @else {
                  {{ f.ini }}
                }
              </span>
              <span class="nombre">{{ f.n.nombre }}</span>
              @if (f.n.patrocinado) { <span class="patrocinado">Patrocinado</span> }
            </a>
          </li>
        }
      </ul>
      @if (hayDespues()) {
        <button type="button" class="flecha despues" aria-label="Ver más negocios" (click)="mover(1)">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M9 5l7 7-7 7" /></svg>
        </button>
      }
    </nav>
  `,
  styleUrl: './carrusel-negocios.scss',
})
export class CarruselNegocios {
  readonly negocios = input.required<Negocio[]>();

  protected readonly fichas = computed(() =>
    ordenCarrusel(visiblesAqui(this.negocios())).map((n) => ({
      n,
      ini: iniciales(n.nombre),
      acento: acentoLegible(n.colorPrimario),
    })),
  );

  protected readonly hayAntes = signal(false);
  protected readonly hayDespues = signal(false);
  private readonly pista = viewChild.required<ElementRef<HTMLUListElement>>('pista');

  constructor() {
    const destroy = inject(DestroyRef);
    afterNextRender(() => {
      const el = this.pista().nativeElement;
      if (typeof ResizeObserver !== 'undefined') {
        const obs = new ResizeObserver(() => this.medir());
        obs.observe(el);
        destroy.onDestroy(() => obs.disconnect());
      }
      this.centrarActivo(false);
    });
    const sub = inject(Router)
      .events.pipe(filter((e) => e instanceof NavigationEnd))
      .subscribe(() => setTimeout(() => this.centrarActivo(true)));
    destroy.onDestroy(() => sub.unsubscribe());
  }

  /** Muestra u oculta las flechas según lo que queda por ver a cada lado. */
  protected medir(): void {
    const el = this.pista().nativeElement;
    this.hayAntes.set(el.scrollLeft > 4);
    this.hayDespues.set(el.scrollLeft + el.clientWidth < el.scrollWidth - 4);
  }

  protected mover(dir: 1 | -1): void {
    const el = this.pista().nativeElement;
    el.scrollBy({ left: dir * el.clientWidth * 0.8, behavior: suave() });
  }

  private centrarActivo(animar: boolean): void {
    const el = this.pista().nativeElement;
    const activo = el.querySelector<HTMLElement>('.ficha.activo');
    if (activo) {
      // Solo se mueve la pista (no la página): centra la ficha dentro del carrusel.
      const destino = activo.offsetLeft - (el.clientWidth - activo.offsetWidth) / 2;
      el.scrollTo({ left: Math.max(0, destino), behavior: animar ? suave() : 'auto' });
    }
    this.medir();
  }
}

function suave(): ScrollBehavior {
  return typeof matchMedia === 'function' && matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth';
}
