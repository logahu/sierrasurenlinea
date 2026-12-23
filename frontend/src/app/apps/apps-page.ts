import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink } from '@angular/router';
import { enlaceWhatsapp } from '../catalogo/contacto';
import { EN_APP } from '../modo-app';

/** WhatsApp de Sierra Sur en Línea (el mismo de Conócenos) para reportar fallas de las apps. */
const WHATSAPP_SITIO = '525540485363';

/**
 * Release "apps-prueba" de GitHub: los workflows Android clientes (TWA) y Android chofer
 * reemplazan estos archivos en cada merge a main. La URL no cambia.
 */
const DESCARGAS = 'https://github.com/logahu/sierrasurenlinea/releases/download/apps-prueba';

interface AppDescarga {
  nombre: string;
  para: string;
  descripcion: string;
  archivo: string;
  icono: string;
  nota?: string;
}

/** Descarga de las apps de Android (versión de prueba). */
@Component({
  selector: 'app-apps-page',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <p class="antetitulo">Apps para Android</p>
    <h1>Descarga nuestras apps</h1>
    <p class="lead">Lleva Sierra Sur en Línea en tu celular, con su propio ícono y avisos de tus pedidos y viajes.</p>

    <aside class="prueba" role="note">
      <strong>🧪 Versión de prueba.</strong>
      Estas apps todavía están en pruebas: pueden tener fallas y cambiar sin aviso. Todavía no están en
      Google Play, por eso se descargan aquí. Si algo no funciona,
      <a [href]="reportar" target="_blank" rel="noopener">avísanos por WhatsApp</a>.
    </aside>

    @if (enApp) {
      <p class="ya-en-app">Ya estás usando la app de Sierra Sur en Línea. 👍</p>
    }

    <ul class="apps">
      @for (a of apps; track a.archivo) {
        <li class="app">
          <span class="icono" aria-hidden="true">{{ a.icono }}</span>
          <div class="texto">
            <h2>{{ a.nombre }}</h2>
            <p class="para">{{ a.para }}</p>
            <p>{{ a.descripcion }}</p>
            @if (a.nota) { <p class="nota">{{ a.nota }}</p> }
          </div>
          <a class="btn descargar" [href]="url(a.archivo)" download>
            Descargar APK <span class="prueba-chip">prueba</span>
          </a>
        </li>
      }
    </ul>

    <section class="bloque">
      <h2>Cómo instalarla</h2>
      <ol class="pasos">
        <li>Toca <strong>Descargar APK</strong> desde tu celular Android (Android 7 o más reciente).</li>
        <li>Abre el archivo descargado. Android te pedirá permitir <strong>«Instalar apps desconocidas»</strong>
          para tu navegador o la app de Archivos: acéptalo solo para esa app.</li>
        <li>Si aparece un aviso de Play Protect, elige <strong>«Instalar de todas formas»</strong>.
          Sale porque la app todavía no viene de Google Play.</li>
        <li>Si ya tenías una versión anterior y no deja instalar la nueva, desinstala la anterior y vuelve a intentarlo.</li>
      </ol>
    </section>

    <section class="bloque">
      <h2>¿Tienes iPhone?</h2>
      <p>Por ahora no hay app para iPhone. Abre <strong>sierrasurenlinea.com.mx</strong> en Safari, toca
        <strong>Compartir</strong> y luego <strong>«Agregar a pantalla de inicio»</strong>: queda con su ícono, como una app.</p>
    </section>

    <p class="pie">Al usar las apps aceptas los <a routerLink="/terminos">términos</a> y el
      <a routerLink="/privacidad">aviso de privacidad</a> del sitio.</p>
  `,
  styles: `
    :host { display: block; max-width: 52rem; margin: 0 auto; padding-top: 1.75rem; line-height: 1.6; }
    h1, h2 { font-family: var(--font-display); font-weight: 600; }
    h1 { font-size: clamp(2rem, 6vw, 3rem); line-height: 1.12; margin: .2rem 0 .9rem; }
    h2 { font-size: 1.3rem; margin: 0 0 .25rem; }
    .antetitulo { margin: 0; color: var(--follaje); font-weight: 700; text-transform: uppercase; letter-spacing: .08em; font-size: .8rem; }
    .lead { font-size: 1.12rem; color: var(--tinta-suave); margin: 0; max-width: 40rem; }
    .prueba {
      margin: 1.5rem 0 0; padding: .9rem 1.1rem; border-radius: .9rem;
      background: color-mix(in srgb, var(--cempasuchil) 16%, var(--superficie));
      border: 1px solid color-mix(in srgb, var(--cempasuchil) 55%, transparent);
    }
    .prueba a { color: inherit; font-weight: 700; }
    .ya-en-app { margin: 1rem 0 0; font-weight: 600; color: var(--follaje); }
    .apps { list-style: none; padding: 0; margin: 1.75rem 0 0; display: grid; gap: 1rem; }
    .app {
      display: grid; grid-template-columns: auto 1fr auto; gap: 1rem; align-items: center;
      padding: 1.1rem 1.25rem; border: 1px solid var(--linea); border-radius: 1.1rem; background: var(--superficie);
    }
    .icono {
      width: 3.25rem; height: 3.25rem; border-radius: .9rem; display: grid; place-items: center;
      font-size: 1.7rem; background: color-mix(in srgb, var(--follaje) 14%, transparent);
    }
    .texto p { margin: .15rem 0 0; }
    .para { color: var(--follaje); font-weight: 600; font-size: .92rem; }
    .nota { font-size: .9rem; color: var(--tinta-suave); }
    .descargar { background: var(--follaje); color: #fff; white-space: nowrap; text-decoration: none; }
    .prueba-chip {
      margin-left: .4rem; padding: .05rem .45rem; border-radius: 99px; font-size: .72rem; font-weight: 700;
      background: rgba(255, 255, 255, .22); text-transform: uppercase; letter-spacing: .04em;
    }
    .bloque { margin-top: 2.5rem; }
    .pasos { margin: .5rem 0 0; padding-left: 1.3rem; display: grid; gap: .45rem; }
    .pie { margin-top: 2.5rem; font-size: .9rem; color: var(--tinta-suave); }
    .pie a { color: inherit; }
    @media (max-width: 40rem) {
      .app { grid-template-columns: auto 1fr; align-items: start; }
      .descargar { grid-column: 1 / -1; justify-content: center; text-align: center; padding: .85rem 1rem; }
    }
  `,
})
export class AppsPage {
  protected readonly enApp = EN_APP;
  protected readonly reportar = enlaceWhatsapp(WHATSAPP_SITIO, 'Hola, encontré un problema en la app de Sierra Sur en Línea (versión de prueba):');

  protected readonly apps: AppDescarga[] = [
    {
      nombre: 'Sierra Sur en Línea',
      para: 'Para clientes',
      icono: '🛍️',
      descripcion: 'Todos los negocios del sitio: pide taxi, flores, mandados con Encarguitos, citas y más, con avisos de tus pedidos.',
      archivo: 'sierrasur-clientes.apk',
    },
    {
      nombre: 'Sierra Sur Chofer',
      para: 'Para choferes de los sitios de taxi',
      icono: '🚕',
      descripcion: 'Tu turno, comida y permisos, y tu ubicación para la base y tus pasajeros, aunque apagues la pantalla.',
      archivo: 'sierrasur-chofer.apk',
      nota: 'Entras con tu número de celular y la contraseña que te da la base de tu sitio.',
    },
  ];

  protected url(archivo: string): string {
    return `${DESCARGAS}/${archivo}`;
  }
}
