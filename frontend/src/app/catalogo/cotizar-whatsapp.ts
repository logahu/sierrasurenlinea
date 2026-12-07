import { Component, computed, input } from '@angular/core';
import { Negocio, Producto } from './catalogo.model';
import { enlaceWhatsapp, mensajeCotizacion } from './contacto';

/**
 * «Cotiza gratis por WhatsApp» (negocios de cotización, p. ej. tapicería): explica que se piden
 * fotos y abre WhatsApp con el mensaje ya escrito. Las fotos se mandan en el chat.
 */
@Component({
  selector: 'app-cotizar-whatsapp',
  template: `
    <section class="cotiza" aria-labelledby="cotiza-titulo">
      <div class="texto">
        <h2 id="cotiza-titulo">{{ producto() ? 'Cotiza un trabajo así' : 'Cotiza gratis por WhatsApp' }}</h2>
        <ol>
          <li><strong>Toma fotos</strong> de tu asiento, volante o mueble: de frente, de lado y de cerca donde esté dañado.</li>
          <li><strong>Mándalas por WhatsApp</strong>: el mensaje ya va escrito, solo agrega tus fotos.</li>
          <li><strong>Recibe tu precio</strong> con el material y cuándo puedes llevarlo.</li>
        </ol>
      </div>
      <a class="btn whatsapp grande" [href]="enlace()" target="_blank" rel="noopener">
        <svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true"><path fill="currentColor" d="M12 2a10 10 0 0 0-8.6 15.1L2 22l5-1.3A10 10 0 1 0 12 2Zm0 18.2a8.2 8.2 0 0 1-4.2-1.1l-.3-.2-3 .8.8-2.9-.2-.3A8.2 8.2 0 1 1 12 20.2Zm4.5-6.1c-.2-.1-1.5-.7-1.7-.8s-.4-.1-.6.1-.7.8-.8 1-.3.2-.5.1a6.7 6.7 0 0 1-3.3-2.9c-.3-.4.3-.4.7-1.3.1-.2 0-.3 0-.4l-.8-1.8c-.2-.5-.4-.4-.6-.4h-.5a1 1 0 0 0-.7.3 3 3 0 0 0-.9 2.2 5.2 5.2 0 0 0 1.1 2.8 11.9 11.9 0 0 0 4.6 4c1.7.7 2.4.8 3.2.7a2.8 2.8 0 0 0 1.8-1.3 2.3 2.3 0 0 0 .2-1.3c-.1-.1-.3-.2-.5-.3Z"/></svg>
        Cotizar por WhatsApp
      </a>
    </section>
  `,
  styles: `
    :host { display: block; margin: .5rem 0 1.5rem; }
    .cotiza {
      display: flex; flex-wrap: wrap; align-items: center; gap: 1rem 1.5rem;
      padding: 1.25rem 1.35rem;
      border-radius: var(--t-radio-contacto, 1rem);
      background: var(--t-caja, var(--superficie));
      border: 1px solid var(--t-linea, var(--linea));
    }
    .texto { flex: 1 1 20rem; min-width: 0; }
    h2 { margin: 0 0 .6rem; font-size: 1.35rem; }
    ol { margin: 0; padding-left: 1.2rem; display: grid; gap: .3rem; color: var(--t-tinta-suave, var(--tinta-suave)); }
    strong { color: var(--t-tinta, var(--tinta)); }
    .btn.whatsapp {
      display: inline-flex; align-items: center; gap: .5rem;
      min-height: 3rem; padding: .75rem 1.3rem; border-radius: 999px;
      background: #1f8f4e; color: #fff; font-weight: 700; text-decoration: none;
    }
    .btn.whatsapp:hover { background: #18773f; }
  `,
})
export class CotizarWhatsapp {
  readonly negocio = input.required<Negocio>();
  /** Si viene de un trabajo, el mensaje lo menciona. */
  readonly producto = input<Producto | null>(null);

  protected readonly enlace = computed(() =>
    enlaceWhatsapp(this.negocio().whatsapp, mensajeCotizacion(this.negocio(), this.producto())),
  );
}
