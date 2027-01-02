import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { EN_APP } from '../modo-app';

/**
 * Aviso para descargar la app de clientes (página /apps). Es la misma app para todo el sitio:
 * se muestra en la portada y en las páginas de citas. Dentro de la app no aparece.
 */
@Component({
  selector: 'app-descarga-app',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (!enApp) {
      <aside class="descarga-app" aria-label="App para Android">
        <span class="icono" aria-hidden="true">📲</span>
        <p>
          <strong>App para Android</strong> <span class="chip">versión de prueba</span><br />
          {{ texto() }}
        </p>
        <a class="btn" routerLink="/apps">Descargar la app</a>
      </aside>
    }
  `,
  styles: `
    :host { display: block; }
    .descarga-app {
      display: flex; align-items: center; gap: .85rem; margin: 1.25rem 0;
      padding: .85rem 1rem; border: 1px dashed var(--t-linea, var(--linea)); border-radius: var(--t-radio-card, 1rem);
      background: var(--t-superficie, var(--superficie));
    }
    .icono { font-size: 1.6rem; }
    p { margin: 0; flex: 1; line-height: 1.45; font-size: .95rem; }
    .chip {
      display: inline-block; padding: .02rem .5rem; border-radius: 99px; font-size: .72rem; font-weight: 700;
      text-transform: uppercase; letter-spacing: .04em;
      background: color-mix(in srgb, var(--cempasuchil) 22%, transparent);
    }
    .btn {
      flex: none; text-decoration: none; padding: .6rem 1.1rem; border: 1px solid var(--t-linea, var(--linea));
      border-radius: 999px; font-weight: 600; color: var(--t-tinta, var(--tinta));
    }
    @media (max-width: 30rem) {
      .descarga-app { flex-wrap: wrap; }
      .btn { width: 100%; text-align: center; }
    }
  `,
})
export class DescargaApp {
  readonly texto = input('Todos los negocios del sitio en tu celular: aparta citas, pide taxi, flores y mandados, con avisos de tus pedidos.');
  protected readonly enApp = EN_APP;
}
