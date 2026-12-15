import { Component, ElementRef, computed, input, signal, viewChild } from '@angular/core';

/** Solo fotos https, del propio sitio o de ejemplo (img/…); el servidor ya las revisó. */
export function esFotoSegura(url: string | null | undefined): url is string {
  return !!url && /^(https:\/\/|\/|img\/)[^\s"'<>]+$/.test(url);
}

/**
 * Carrusel de fotos del negocio: se desliza con el dedo o con las flechas, sin avanzar solo.
 * Las fotos están en el almacenamiento del sitio, así que no carga nada de Instagram.
 */
@Component({
  selector: 'app-carrusel-fotos',
  template: `
    @if (validas().length) {
      <section class="carrusel" aria-roledescription="carrusel" aria-labelledby="carrusel-titulo">
        <div class="cabeza">
          <h2 id="carrusel-titulo" class="section-title">Galería</h2>
          @if (validas().length > 1) {
            <div class="flechas">
              <button type="button" (click)="ir(actual() - 1)" [disabled]="actual() === 0" aria-label="Foto anterior">
                <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true"><path fill="currentColor" d="M15.4 5.4 14 4l-8 8 8 8 1.4-1.4L8.8 12z" /></svg>
              </button>
              <button type="button" (click)="ir(actual() + 1)" [disabled]="alFinal()" aria-label="Foto siguiente">
                <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true"><path fill="currentColor" d="M8.6 18.6 10 20l8-8-8-8-1.4 1.4 6.6 6.6z" /></svg>
              </button>
            </div>
          }
        </div>
        <ul #pista class="pista" (scroll)="alDesplazar()" tabindex="0" aria-label="Fotos de {{ nombre() }}">
          @for (f of validas(); track f; let i = $index) {
            <li aria-roledescription="foto" [attr.aria-label]="'Foto ' + (i + 1) + ' de ' + validas().length">
              <img [src]="f" [alt]="nombre() + ', foto ' + (i + 1)" [attr.loading]="i < 2 ? 'eager' : 'lazy'" width="640" height="640" />
            </li>
          }
        </ul>
        @if (validas().length > 1) {
          <div class="puntos">
            @for (f of validas(); track f; let i = $index) {
              <button type="button" [class.activo]="i === actual()" [attr.aria-current]="i === actual() ? 'true' : null"
                      [attr.aria-label]="'Ver foto ' + (i + 1)" (click)="ir(i)"></button>
            }
          </div>
        }
      </section>
    }
  `,
  styles: `
    :host { display: block; margin: 0 0 1.75rem; }
    .cabeza { display: flex; align-items: center; justify-content: space-between; gap: 1rem; }
    .flechas { display: flex; gap: .4rem; }
    .flechas button {
      width: 2.4rem; height: 2.4rem; border-radius: 50%; display: grid; place-items: center; cursor: pointer;
      border: 1px solid var(--t-linea, var(--linea)); background: var(--t-superficie, var(--superficie)); color: inherit;
    }
    .flechas button:disabled { opacity: .35; cursor: default; }
    .flechas button:focus-visible, .puntos button:focus-visible, .pista:focus-visible {
      outline: 3px solid var(--acento, #0a7482); outline-offset: 2px;
    }
    .pista {
      list-style: none; margin: 0; padding: 0 0 .25rem; position: relative; display: grid; gap: .75rem;
      grid-auto-flow: column; grid-auto-columns: min(85%, 20rem);
      overflow-x: auto; scroll-snap-type: x mandatory; scroll-behavior: smooth; scrollbar-width: none;
    }
    .pista::-webkit-scrollbar { display: none; }
    li { scroll-snap-align: start; border-radius: var(--t-radio-card, .9rem); overflow: hidden; background: var(--fondo-alt, #eee); }
    img { display: block; width: 100%; height: auto; aspect-ratio: 1; object-fit: cover; }
    li { align-self: start; }
    .puntos { display: flex; justify-content: center; gap: .45rem; margin-top: .7rem; }
    .puntos button {
      width: .55rem; height: .55rem; padding: 0; border: 0; border-radius: 999px; cursor: pointer;
      background: color-mix(in srgb, currentColor 25%, transparent); transition: width .2s;
    }
    .puntos button.activo { width: 1.4rem; background: var(--acento, var(--rosa, #0a7482)); }
    @media (prefers-reduced-motion: reduce) { .pista { scroll-behavior: auto; } .puntos button { transition: none; } }
  `,
})
export class CarruselFotos {
  readonly fotos = input<string[] | null | undefined>([]);
  readonly nombre = input<string>('');

  private readonly pista = viewChild<ElementRef<HTMLUListElement>>('pista');
  protected readonly validas = computed(() => [...new Set((this.fotos() ?? []).filter(esFotoSegura))]);
  protected readonly actual = signal(0);
  protected readonly alFinal = signal(false);

  /** Lleva la foto {@code i} al inicio de la pista. */
  ir(i: number): void {
    const el = this.pista()?.nativeElement;
    const total = this.validas().length;
    if (!el || !total) return;
    const destino = Math.max(0, Math.min(total - 1, i));
    const li = el.children[destino] as HTMLElement | undefined;
    this.actual.set(destino);
    el.scrollTo?.({ left: li?.offsetLeft ?? 0 });
  }

  protected alDesplazar(): void {
    const el = this.pista()?.nativeElement;
    if (!el) return;
    const hijos = [...el.children] as HTMLElement[];
    let cercano = 0;
    hijos.forEach((h, i) => {
      if (Math.abs(h.offsetLeft - el.scrollLeft) < Math.abs(hijos[cercano].offsetLeft - el.scrollLeft)) cercano = i;
    });
    this.alFinal.set(el.scrollLeft + el.clientWidth >= el.scrollWidth - 2);
    this.actual.set(this.alFinal() ? hijos.length - 1 : cercano);
  }
}
