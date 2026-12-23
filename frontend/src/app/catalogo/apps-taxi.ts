import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink } from '@angular/router';
import { EN_APP } from '../modo-app';

/**
 * Aviso en la página de un sitio de taxis: descarga de la app para pasajeros y de la app del
 * chofer (página /apps). Dentro de la app de clientes solo se ofrece la del chofer.
 */
@Component({
  selector: 'app-apps-taxi',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <aside class="apps-taxi" aria-label="Apps para Android">
      <span class="icono" aria-hidden="true">📲</span>
      <p>
        <strong>Apps para Android</strong> <span class="chip">versión de prueba</span><br />
        @if (!enApp) { Pide tu taxi desde la app de Sierra Sur en Línea. }
        ¿Eres chofer del sitio? Descarga la app del chofer.
      </p>
      <a class="btn" routerLink="/apps">Descargar</a>
    </aside>
  `,
  styles: `
    .apps-taxi {
      display: flex; align-items: center; gap: .85rem; margin: 1.25rem 0;
      padding: .85rem 1rem; border: 1px dashed var(--linea); border-radius: 1rem; background: var(--superficie);
    }
    .icono { font-size: 1.6rem; }
    p { margin: 0; flex: 1; line-height: 1.45; font-size: .95rem; }
    .chip {
      display: inline-block; padding: .02rem .5rem; border-radius: 99px; font-size: .72rem; font-weight: 700;
      text-transform: uppercase; letter-spacing: .04em;
      background: color-mix(in srgb, var(--cempasuchil) 22%, transparent);
    }
    .btn { flex: none; text-decoration: none; padding: .6rem 1.1rem; border: 1px solid var(--linea); border-radius: 999px; font-weight: 600; color: var(--tinta); }
    @media (max-width: 30rem) {
      .apps-taxi { flex-wrap: wrap; }
      .btn { width: 100%; justify-content: center; text-align: center; }
    }
  `,
})
export class AppsTaxi {
  protected readonly enApp = EN_APP;
}
