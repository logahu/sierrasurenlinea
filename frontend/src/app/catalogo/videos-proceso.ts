import { Component, computed, inject, input, signal } from '@angular/core';
import { VideosYoutube, esIdYoutube, miniaturaYoutube } from './videos-youtube';

/**
 * «Así trabajamos»: videos cortos del proceso (Shorts de YouTube) en tarjetas verticales.
 * Primero se ve la portada; el video se carga solo al tocarla.
 */
@Component({
  selector: 'app-videos-proceso',
  template: `
    @if (validos().length) {
      <section class="proceso" aria-labelledby="proceso-titulo">
        <h2 id="proceso-titulo" class="section-title">Así trabajamos</h2>
        <ul>
          @for (v of validos(); track v; let i = $index) {
            <li>
              @if (reproduciendo() === v) {
                <iframe [src]="embeds().get(v)" [title]="'Video del proceso ' + (i + 1)"
                        allow="autoplay; encrypted-media; fullscreen; picture-in-picture" allowfullscreen></iframe>
              } @else {
                <button type="button" (click)="reproduciendo.set(v)" [attr.aria-label]="'Ver video del proceso ' + (i + 1)">
                  <img [src]="miniatura(v)" alt="" loading="lazy" />
                  <span class="play" aria-hidden="true">
                    <svg viewBox="0 0 24 24" width="30" height="30"><path fill="currentColor" d="M8 5.5v13l11-6.5z" /></svg>
                  </span>
                </button>
              }
            </li>
          }
        </ul>
      </section>
    }
  `,
  styles: `
    :host { display: block; margin: 0 0 1.75rem; }
    ul {
      list-style: none; margin: 0; padding: 0 0 .25rem; display: grid; gap: .9rem;
      grid-auto-flow: column; grid-auto-columns: minmax(11rem, 15rem); overflow-x: auto; scroll-snap-type: x mandatory;
    }
    li {
      position: relative; aspect-ratio: 9 / 16; border-radius: var(--t-radio-card, .9rem); overflow: hidden;
      background: #111; scroll-snap-align: start;
    }
    button { all: unset; cursor: pointer; display: block; width: 100%; height: 100%; position: relative; }
    button:focus-visible { outline: 3px solid var(--acento, #0a7482); outline-offset: -3px; }
    img, iframe { width: 100%; height: 100%; object-fit: cover; border: 0; display: block; }
    .play {
      position: absolute; left: 50%; top: 50%; translate: -50% -50%; width: 3.5rem; height: 3.5rem; border-radius: 50%;
      display: grid; place-items: center; background: rgba(255, 255, 255, .92); color: #111;
      box-shadow: 0 4px 16px rgba(0, 0, 0, .35);
    }
    button:hover .play { background: var(--acento, #0a7482); color: #fff; }
  `,
})
export class VideosProceso {
  readonly ids = input<string[] | null | undefined>([]);

  private readonly videos = inject(VideosYoutube);
  protected readonly reproduciendo = signal<string | null>(null);
  protected readonly validos = computed(() => (this.ids() ?? []).filter(esIdYoutube));
  protected readonly miniatura = (id: string) => miniaturaYoutube(id);
  /** Una sola dirección por video: si se armara en cada revisión, el iframe se recargaría. */
  protected readonly embeds = computed(() => new Map(this.validos().map((v) => [v, this.videos.embed(v, { autoplay: 1 })])));
}
