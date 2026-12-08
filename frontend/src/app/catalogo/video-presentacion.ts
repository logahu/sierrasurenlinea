import { Component, DestroyRef, ElementRef, afterNextRender, computed, inject, input, signal, viewChild } from '@angular/core';
import { VideosYoutube, esIdYoutube, miniaturaYoutube, repetirFragmento } from './videos-youtube';

/**
 * Video de presentación arriba de la página de un negocio: se repite en silencio un fragmento
 * (inicio–fin, en segundos) y «Ver presentación» abre el video completo con sonido.
 * Con «reducir movimiento» se muestra solo la portada.
 */
@Component({
  selector: 'app-video-presentacion',
  template: `
    @if (fondo(); as url) {
      <section class="presentacion" [attr.aria-label]="'Presentación de ' + nombre()">
        @if (movimiento()) {
          <iframe #fragmento class="fondo" [src]="url" title="Fragmento de la presentación" tabindex="-1" aria-hidden="true"
                  allow="autoplay; encrypted-media" loading="lazy"></iframe>
        } @else {
          <img class="fondo" [src]="portada()" alt="" />
        }
        <div class="velo">
          <button type="button" class="ver" (click)="abrir()">
            <svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true"><path fill="currentColor" d="M8 5.5v13l11-6.5z" /></svg>
            Ver presentación
          </button>
        </div>
      </section>

      <dialog #dialogo class="completo" aria-label="Presentación" (close)="abierto.set(false)" (click)="clicFuera($event)">
        <button type="button" class="cerrar" aria-label="Cerrar" (click)="dialogo.close()">
          <svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true"><path fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" d="M6 6l12 12M18 6 6 18" /></svg>
        </button>
        @if (abierto() && completo(); as url) {
          <iframe [src]="url" [title]="'Presentación de ' + nombre()" allow="autoplay; encrypted-media; fullscreen; picture-in-picture" allowfullscreen></iframe>
        }
      </dialog>
    }
  `,
  styles: `
    :host { display: block; margin: 1rem 0 1.25rem; }
    .presentacion {
      position: relative; overflow: hidden; aspect-ratio: 16 / 9; max-height: 70vh; width: 100%;
      border-radius: var(--t-radio-contacto, 1rem); background: #111;
    }
    .fondo { position: absolute; inset: 0; width: 100%; height: 100%; border: 0; object-fit: cover; pointer-events: none; }
    .velo {
      position: absolute; inset: 0; display: flex; align-items: flex-end; justify-content: center; padding: 1.25rem;
      background: linear-gradient(to top, rgba(0, 0, 0, .55), rgba(0, 0, 0, 0) 45%);
    }
    .ver {
      display: inline-flex; align-items: center; gap: .5rem; min-height: 3rem; padding: .7rem 1.4rem;
      border: 0; border-radius: 999px; cursor: pointer; font: inherit; font-weight: 700;
      background: #fff; color: #111; box-shadow: 0 4px 18px rgba(0, 0, 0, .3);
    }
    .ver:hover { background: var(--acento, #0a7482); color: #fff; }
    .completo {
      width: min(96vw, 1100px); padding: 0; border: 0; border-radius: .75rem; background: #000; overflow: visible;
      &::backdrop { background: rgba(0, 0, 0, .8); }
      iframe { display: block; width: 100%; aspect-ratio: 16 / 9; border: 0; border-radius: .75rem; }
    }
    .cerrar {
      position: absolute; top: -3rem; right: 0; width: 2.75rem; height: 2.75rem; border: 0; border-radius: 50%;
      background: #fff; color: #111; cursor: pointer; display: grid; place-items: center;
    }
  `,
})
export class VideoPresentacion {
  readonly id = input.required<string>();
  readonly inicio = input<number | null | undefined>(null);
  readonly fin = input<number | null | undefined>(null);
  readonly nombre = input('el negocio');

  private readonly videos = inject(VideosYoutube);
  private readonly destroy = inject(DestroyRef);
  private readonly fragmento = viewChild<ElementRef<HTMLIFrameElement>>('fragmento');
  private readonly dialogo = viewChild<ElementRef<HTMLDialogElement>>('dialogo');

  protected readonly abierto = signal(false);
  protected readonly movimiento = signal(
    typeof matchMedia === 'undefined' || !matchMedia('(prefers-reduced-motion: reduce)').matches,
  );

  private readonly desde = computed(() => Math.max(0, this.inicio() ?? 0));
  private readonly hasta = computed(() => this.fin() ?? this.desde() + 10);

  protected readonly portada = computed(() => miniaturaYoutube(this.id()));
  protected readonly fondo = computed(() =>
    esIdYoutube(this.id())
      ? this.videos.embed(this.id(), {
          autoplay: 1, mute: 1, controls: 0, disablekb: 1, fs: 0, iv_load_policy: 3, enablejsapi: 1,
          start: this.desde(), end: this.hasta(),
        })
      : null,
  );
  protected readonly completo = computed(() => this.videos.embed(this.id(), { autoplay: 1 }));

  constructor() {
    afterNextRender(() => {
      const f = this.fragmento();
      if (f) repetirFragmento(f, this.desde(), this.destroy);
    });
  }

  protected abrir(): void {
    this.abierto.set(true);
    this.dialogo()?.nativeElement.showModal();
  }

  /** Clic en el fondo oscuro (fuera del video) cierra. */
  protected clicFuera(e: MouseEvent): void {
    if (e.target === this.dialogo()?.nativeElement) this.dialogo()?.nativeElement.close();
  }
}
