import { Component, computed, inject, input, signal } from '@angular/core';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { embedInstagram, enlaceVideoInstagram, esCodigoInstagram, esUsuarioInstagram, perfilInstagram } from './redes';

/**
 * «En Instagram»: reels o publicaciones del negocio. Primero una tarjeta propia (sin pedir nada a
 * Instagram); el reproductor de Instagram, con sus cookies, se carga solo cuando alguien toca una.
 * Así la página no necesita aviso de cookies (regla 5 del checklist legal).
 */
@Component({
  selector: 'app-videos-instagram',
  template: `
    @if (validos().length) {
      <section class="ig" aria-labelledby="ig-titulo">
        <div class="cabeza">
          <h2 id="ig-titulo" class="section-title">En Instagram</h2>
          @if (perfil(); as p) {
            <a class="ver-perfil" [href]="p" target="_blank" rel="noopener">&#64;{{ usuario() }} ↗</a>
          }
        </div>
        <ul>
          @for (v of validos(); track v; let i = $index) {
            <li [class.abierto]="abiertos().has(v)">
              @if (abiertos().has(v)) {
                <iframe [src]="embeds().get(v)" [title]="'Video ' + (i + 1) + ' de ' + nombre() + ' en Instagram'"
                        allow="autoplay; encrypted-media; fullscreen; picture-in-picture" allowfullscreen loading="lazy"></iframe>
              } @else {
                <button type="button" (click)="abrir(v)" [attr.aria-label]="'Ver video ' + (i + 1) + ' en Instagram'">
                  @if (portada()) { <img [src]="portada()" alt="" loading="lazy" /> }
                  <span class="play" aria-hidden="true">
                    <svg viewBox="0 0 24 24" width="30" height="30"><path fill="currentColor" d="M8 5.5v13l11-6.5z" /></svg>
                  </span>
                  <span class="pie">
                    <svg viewBox="0 0 24 24" width="16" height="16" aria-hidden="true"><path fill="currentColor" d="M12 7.3a4.7 4.7 0 1 0 0 9.4 4.7 4.7 0 0 0 0-9.4Zm0 7.7a3 3 0 1 1 0-6 3 3 0 0 1 0 6Zm6-7.9a1.1 1.1 0 1 1-2.2 0 1.1 1.1 0 0 1 2.2 0ZM21 8.2c-.1-1.6-.4-3-1.6-4.1S16.8 2.6 15.2 2.5c-1.6-.1-4.7-.1-6.4 0-1.6.1-3 .4-4.1 1.6S3.1 6.6 3 8.2c-.1 1.6-.1 6.4 0 8 .1 1.6.4 3 1.6 4.1s2.5 1.5 4.1 1.6c1.6.1 4.7.1 6.4 0 1.6-.1 3-.4 4.1-1.6s1.5-2.5 1.6-4.1c.1-1.6.1-6.4.2-8Zm-2.1 9.8a3.2 3.2 0 0 1-1.8 1.8c-1.3.5-4.2.4-5.1.4s-3.9.1-5.1-.4a3.2 3.2 0 0 1-1.8-1.8c-.5-1.3-.4-4.2-.4-5.5s-.1-4.3.4-5.5a3.2 3.2 0 0 1 1.8-1.8c1.3-.5 4.2-.4 5.1-.4s3.9-.1 5.1.4a3.2 3.2 0 0 1 1.8 1.8c.5 1.3.4 4.2.4 5.5s.1 4.3-.4 5.5Z"/></svg>
                    Ver en Instagram
                  </span>
                </button>
              }
            </li>
          }
        </ul>
        <p class="nota">Al abrir un video se carga el reproductor de Instagram.
          <a [href]="enlace(validos()[0])" target="_blank" rel="noopener">Abrir en Instagram</a></p>
      </section>
    }
  `,
  styles: `
    :host { display: block; margin: 0 0 1.75rem; }
    .cabeza { display: flex; align-items: baseline; justify-content: space-between; gap: 1rem; flex-wrap: wrap; }
    .ver-perfil { font-weight: 600; color: var(--acento, var(--rosa)); text-decoration: none; }
    .ver-perfil:hover { text-decoration: underline; }
    ul {
      list-style: none; margin: 0; padding: 0 0 .25rem; display: grid; gap: .9rem;
      grid-auto-flow: column; grid-auto-columns: minmax(11rem, 15rem); overflow-x: auto; scroll-snap-type: x mandatory;
    }
    li {
      position: relative; aspect-ratio: 9 / 16; border-radius: var(--t-radio-card, .9rem); overflow: hidden;
      background: #111; scroll-snap-align: start;
    }
    li.abierto { grid-column: span 1; aspect-ratio: auto; height: 34rem; background: #fff; }
    button { all: unset; cursor: pointer; display: block; width: 100%; height: 100%; position: relative;
      background: color-mix(in srgb, var(--acento, #d08889) 35%, #111); }
    button:focus-visible { outline: 3px solid var(--acento, #0a7482); outline-offset: -3px; }
    img { position: absolute; inset: 0; width: 100%; height: 100%; object-fit: contain; padding: 18%; box-sizing: border-box; opacity: .9; }
    iframe { width: 100%; height: 100%; border: 0; display: block; }
    .play {
      position: absolute; left: 50%; top: 50%; translate: -50% -50%; width: 3.5rem; height: 3.5rem; border-radius: 50%;
      display: grid; place-items: center; background: rgba(255, 255, 255, .92); color: #111;
      box-shadow: 0 4px 16px rgba(0, 0, 0, .35);
    }
    button:hover .play { background: var(--acento, #0a7482); color: #fff; }
    .pie {
      position: absolute; left: 0; right: 0; bottom: 0; display: flex; gap: .4rem; align-items: center; justify-content: center;
      padding: .7rem; color: #fff; font-size: .85rem; font-weight: 600; background: linear-gradient(transparent, rgba(0,0,0,.55));
    }
    .nota { margin: .5rem 0 0; font-size: .82rem; color: var(--t-tinta-suave, var(--tinta-suave)); }
    .nota a { color: inherit; }
  `,
})
export class VideosInstagram {
  readonly codigos = input<string[] | null | undefined>([]);
  readonly usuario = input<string | null | undefined>(null);
  readonly nombre = input<string>('');
  /** El logo del negocio, sobre la tarjeta mientras no se abre el video. */
  readonly portada = input<string | null | undefined>(null);

  private readonly sanitizer = inject(DomSanitizer);
  protected readonly abiertos = signal<ReadonlySet<string>>(new Set());
  protected readonly validos = computed(() => (this.codigos() ?? []).filter(esCodigoInstagram));
  protected readonly perfil = computed(() => (esUsuarioInstagram(this.usuario()) ? perfilInstagram(this.usuario()!) : null));
  protected readonly enlace = enlaceVideoInstagram;
  /** Una sola dirección por video (validada arriba): si se armara en cada revisión, el iframe se recargaría. */
  protected readonly embeds = computed(
    () => new Map<string, SafeResourceUrl>(this.validos().map((c) => [c, this.sanitizer.bypassSecurityTrustResourceUrl(embedInstagram(c))])),
  );

  protected abrir(codigo: string): void {
    this.abiertos.update((s) => new Set(s).add(codigo));
  }
}
