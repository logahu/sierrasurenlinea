import { Component, inject } from '@angular/core';
import { TemporadaService } from './temporada';

/**
 * Tira de papel picado colgada bajo la barra del sitio. Toma los colores de la paleta
 * (--rosa, --cempasuchil, --follaje), que cada temporada redefine en src/temporadas/.
 * Solo aparece cuando hay temporada activa.
 */
@Component({
  selector: 'app-papel-picado',
  template: `
    @if (temporada.actual()) {
      <svg class="papel-picado" width="100%" height="30" aria-hidden="true" focusable="false">
        <defs>
          <pattern id="papel-picado" width="120" height="30" patternUnits="userSpaceOnUse">
            @for (b of banderas; track b.x) {
              <g [attr.transform]="'translate(' + b.x + ' 0) rotate(' + b.giro + ' 20 2)'">
                <path [attr.fill]="b.color" d="M2 2H38V22L34 27L30 22L26 27L22 22L18 27L14 22L10 27L6 22L2 27Z" />
                <!-- calado: estrella al centro, rombos y una fila de puntitos -->
                <path fill="var(--fondo)" d="M20 6.5l1.6 3.4 3.7.4-2.8 2.5.8 3.6-3.3-1.9-3.3 1.9.8-3.6-2.8-2.5 3.7-.4Z" />
                <path fill="var(--fondo)" d="M8 8l2 2.5-2 2.5-2-2.5ZM32 8l2 2.5-2 2.5-2-2.5Z" />
                <circle fill="var(--fondo)" cx="10" cy="19" r="1" /><circle fill="var(--fondo)" cx="15" cy="19" r="1" />
                <circle fill="var(--fondo)" cx="20" cy="19.5" r="1" /><circle fill="var(--fondo)" cx="25" cy="19" r="1" />
                <circle fill="var(--fondo)" cx="30" cy="19" r="1" />
              </g>
            }
            <path d="M0 2H120" stroke="var(--tinta-suave)" stroke-width=".8" />
          </pattern>
        </defs>
        <rect width="100%" height="30" fill="url(#papel-picado)" />
      </svg>
    }
  `,
  styles: `
    :host { display: block; pointer-events: none; }
    .papel-picado { display: block; }
  `,
})
export class PapelPicado {
  protected readonly temporada = inject(TemporadaService);
  protected readonly banderas = [
    { x: 0, giro: -2, color: 'var(--rosa)' },
    { x: 40, giro: 1.5, color: 'var(--cempasuchil)' },
    { x: 80, giro: -1, color: 'var(--follaje)' },
  ];
}

/** Piñata de siete picos que se mece colgada de su cuerda. Adorno de la portada en Navidad. */
@Component({
  selector: 'app-pinata',
  template: `
    <svg viewBox="0 0 120 130" aria-hidden="true" focusable="false">
      <path d="M60 0V40" stroke="var(--tinta-suave)" stroke-width="1.5" />
      <g class="mecer">
        @for (p of picos; track p.i) {
          <path [attr.d]="p.cono" [attr.fill]="p.color" stroke="var(--tinta)" stroke-width="1.2" stroke-linejoin="round" />
          <path [attr.d]="p.flecos" [attr.stroke]="p.fleco" stroke-width="2" stroke-linecap="round" fill="none" />
        }
        <circle cx="60" cy="70" r="20" fill="var(--cempasuchil)" stroke="var(--tinta)" stroke-width="1.2" />
        <path d="M41 66Q60 58 79 66M41 75Q60 83 79 75" stroke="var(--rosa)" stroke-width="3" fill="none" />
        <circle cx="60" cy="70" r="4" fill="var(--follaje)" />
      </g>
    </svg>
  `,
  styles: `
    :host { display: block; width: var(--tam, 6.5rem); }
    svg { display: block; width: 100%; height: auto; overflow: visible; }
    .mecer { transform-origin: 60px 0; transform-box: view-box; }
    @media (prefers-reduced-motion: no-preference) {
      .mecer { animation: mecer 5s ease-in-out infinite; }
    }
    @keyframes mecer {
      0%, 100% { transform: rotate(-5deg); }
      50% { transform: rotate(5deg); }
    }
  `,
})
export class Pinata {
  private static readonly colores = ['var(--rosa)', 'var(--follaje)', 'var(--rosa-oscuro)'];
  private static readonly flecos = ['var(--cempasuchil)', 'var(--rosa)', 'var(--follaje)'];

  /** Siete conos alrededor del centro, girados para que ninguno tape la cuerda. */
  protected readonly picos = Array.from({ length: 7 }, (_, i) => {
    const cx = 60, cy = 70, base = 15, largo = 46, ancho = 9;
    const a = ((-90 + 360 / 14 + (360 / 7) * i) * Math.PI) / 180;
    const p = (r: number, d: number) => {
      const x = cx + Math.cos(a) * r - Math.sin(a) * d;
      const y = cy + Math.sin(a) * r + Math.cos(a) * d;
      return `${x.toFixed(1)} ${y.toFixed(1)}`;
    };
    return {
      i,
      cono: `M${p(base, -ancho)}L${p(largo, 0)}L${p(base, ancho)}Z`,
      flecos: `M${p(largo, 0)}L${p(largo + 9, -4)}M${p(largo, 0)}L${p(largo + 10, 0)}M${p(largo, 0)}L${p(largo + 9, 4)}`,
      color: Pinata.colores[i % 3],
      fleco: Pinata.flecos[i % 3],
    };
  });
}

/**
 * Rosca de Reyes vista desde arriba: el pan, las tiras de pasta de azúcar y el ate.
 * Adorno de la portada del 2 al 6 de enero. Colores fijos de pan y azúcar (así es la rosca)
 * y el ate con la paleta de la temporada.
 */
@Component({
  selector: 'app-rosca',
  template: `
    <svg viewBox="0 0 140 100" aria-hidden="true" focusable="false">
      <ellipse cx="70" cy="54" rx="64" ry="40" fill="#8c5426" />
      <ellipse cx="70" cy="50" rx="62" ry="38" fill="#c98a4b" stroke="#7a4a22" stroke-width="1.2" />
      <ellipse cx="70" cy="50" rx="30" ry="16" fill="var(--fondo)" stroke="#7a4a22" stroke-width="1.2" />
      @for (t of tiras; track t.i) {
        <path [attr.d]="t.d" fill="#f6ead2" stroke="#d9c29a" stroke-width=".8" />
      }
      @for (a of ates; track a.i) {
        <rect [attr.x]="a.x - 7" [attr.y]="a.y - 3.2" width="14" height="6.4" rx="2.6"
              [attr.fill]="a.color" [attr.transform]="'rotate(' + a.giro + ' ' + a.x + ' ' + a.y + ')'" />
      }
    </svg>
  `,
  styles: `
    :host { display: block; width: var(--tam, 7rem); }
    svg { display: block; width: 100%; height: auto; }
  `,
})
export class Rosca {
  private static readonly colores = ['var(--rosa)', 'var(--follaje)', 'var(--cempasuchil)'];

  /** Punto del anillo (entre el hueco y el borde) en el ángulo a; f = 0 hueco, 1 borde. */
  private static punto(a: number, f: number): [number, number] {
    const rx = 30 + (62 - 30) * f;
    const ry = 16 + (38 - 16) * f;
    return [70 + Math.cos(a) * rx, 50 + Math.sin(a) * ry];
  }

  /** Ocho tiras de azúcar que cruzan el pan. */
  protected readonly tiras = Array.from({ length: 8 }, (_, i) => {
    const a = (i / 8) * 2 * Math.PI + 0.2;
    const ancho = 0.13;
    const [x1, y1] = Rosca.punto(a - ancho, 0.12);
    const [x2, y2] = Rosca.punto(a + ancho, 0.12);
    const [x3, y3] = Rosca.punto(a + ancho * 0.8, 0.9);
    const [x4, y4] = Rosca.punto(a - ancho * 0.8, 0.9);
    const f = (n: number) => n.toFixed(1);
    return { i, d: `M${f(x1)} ${f(y1)}L${f(x2)} ${f(y2)}L${f(x3)} ${f(y3)}L${f(x4)} ${f(y4)}Z` };
  });

  /** Un ate entre cada par de tiras. */
  protected readonly ates = Array.from({ length: 8 }, (_, i) => {
    const a = ((i + 0.5) / 8) * 2 * Math.PI + 0.2;
    const [x, y] = Rosca.punto(a, 0.52);
    const giro = (Math.atan2(Math.cos(a) * 38, -Math.sin(a) * 62) * 180) / Math.PI + 90;
    return { i, x: +x.toFixed(1), y: +y.toFixed(1), giro: Math.round(giro), color: Rosca.colores[i % 3] };
  });
}
