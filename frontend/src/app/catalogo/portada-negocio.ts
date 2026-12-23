import { Component, computed, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { PAGINAS_CON_APARTADO } from './apartado-en-pagina';
import { Negocio } from './catalogo.model';
import { enlaceWhatsapp, mensajeNegocio } from './contacto';
import { direccionCorta, enlaceLlegarNegocio } from './ubicacion-negocio';

/** Portada de un negocio con el diseño de las demos: franja de color, logo, datos y accesos rápidos. */
@Component({
  selector: 'app-portada-negocio',
  imports: [RouterLink],
  template: `
    @let n = negocio();
    <a class="volver" routerLink="/">← Todos los negocios</a>
    <section class="tarjeta">
      <div class="franja" aria-hidden="true"></div>
      <div class="cuerpo">
        <div class="logo">
          @if (logo(); as l) { <img [src]="l" alt="" width="100" height="97" /> } @else { <span>{{ n.nombre.trim().charAt(0) }}</span> }
        </div>
        <div class="datos">
          <h1>{{ n.nombre }}</h1>
          @if (n.descripcion || n.eslogan) { <p>{{ n.descripcion || n.eslogan }}</p> }
          <p class="donde">
            @if (direccion()) { <span>{{ direccion() }}</span> }
            @if (n.horario) { <span>{{ n.horario }}</span> }
          </p>
        </div>
        <div class="accesos">
          <a class="btn whatsapp" [href]="whatsapp()" target="_blank" rel="noopener">WhatsApp</a>
          @if (llegar(); as url) { <a class="btn claro" [href]="url" target="_blank" rel="noopener">Cómo llegar</a> }
          @if (n.googleMapsUrl) { <a class="btn claro" [href]="n.googleMapsUrl" target="_blank" rel="noopener">Ver en Google Maps</a> }
          <a class="btn claro" routerLink="/ayuda" [queryParams]="{ negocio: n.slug }">{{ ayuda() }}</a>
        </div>
      </div>
    </section>
  `,
  styles: `
    :host { display: block; padding: 1.25rem 0 0; }
    .volver { display: inline-block; margin-bottom: .8rem; color: var(--t-tinta-suave); text-decoration: none; font-size: .92rem; }
    .volver:hover { color: var(--t-acento-texto); }
    .tarjeta {
      background: var(--t-superficie); border: 1px solid var(--t-linea); border-radius: 1.25rem; overflow: hidden;
      box-shadow: 0 1px 2px rgb(42 31 26 / .06), 0 6px 20px rgb(42 31 26 / .07);
    }
    .franja { height: 7rem; background: var(--portada-franja, var(--t-acento-texto)); }
    .cuerpo { display: flex; flex-wrap: wrap; align-items: flex-start; gap: .75rem 1.4rem; padding: 0 1.75rem 1.5rem; }
    .logo {
      flex: none; display: grid; place-items: center; width: 7.75rem; height: 7.75rem; box-sizing: border-box; margin-top: -3.6rem;
      background: var(--t-superficie); border: 1px solid var(--t-linea); border-radius: 1.5rem;
    }
    .logo img { width: 80%; height: 80%; object-fit: contain; }
    .logo span { font-family: var(--t-fuente-titulo); font-weight: 700; font-size: 3.2rem; color: var(--t-acento-texto); }
    .datos { flex: 1 1 19rem; min-width: 0; padding-top: 1rem; }
    h1 {
      margin: 0; font-family: var(--t-fuente-titulo); font-weight: 600; font-size: clamp(2rem, 5vw, 2.6rem);
      line-height: 1.02; color: var(--t-tinta);
    }
    p { margin: .5rem 0 0; color: var(--t-tinta-suave); line-height: 1.45; }
    .donde { display: flex; flex-wrap: wrap; gap: .1rem 1.1rem; color: var(--t-tinta); font-weight: 600; }
    .accesos { flex: 0 1 22.5rem; display: flex; flex-wrap: wrap; justify-content: flex-end; gap: .5rem; padding-top: 1.1rem; }
    .btn.whatsapp { background: #0d7a3f; }
    .btn.claro { background: var(--t-superficie); color: var(--t-tinta); border-color: var(--t-linea); }
    @media (max-width: 40rem) {
      .franja { height: 5rem; }
      .cuerpo { padding: 0 1.1rem 1.25rem; }
      .logo { width: 6.25rem; height: 6.25rem; margin-top: -3rem; }
      .datos { flex-basis: 100%; padding-top: 0; }
      .accesos { flex-basis: 100%; justify-content: flex-start; padding-top: .25rem; }
    }
  `,
})
export class PortadaNegocio {
  readonly negocio = input.required<Negocio>();
  /** Texto del enlace a la guía de Ayuda. */
  readonly ayuda = input('¿Cómo aparto?');

  protected readonly logo = computed(() => PAGINAS_CON_APARTADO[this.negocio().slug]?.logo ?? this.negocio().portadaUrl);
  protected readonly direccion = computed(() => (this.negocio().atencionEnLocal ? direccionCorta(this.negocio()) : ''));
  protected readonly llegar = computed(() => enlaceLlegarNegocio(this.negocio()));
  protected readonly whatsapp = computed(() => enlaceWhatsapp(this.negocio().whatsapp, mensajeNegocio(this.negocio())));
}
