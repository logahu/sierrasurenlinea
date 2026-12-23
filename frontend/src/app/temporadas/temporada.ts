import { Injectable, signal } from '@angular/core';

/**
 * Temporadas del sitio (Navidad, Reyes, 14 de febrero…): cambian la paleta y agregan adornos
 * en la barra y la portada. Los estilos viven en src/temporadas/; aquí solo el calendario.
 *
 * Para agregar una temporada:
 *  1. Súmala a TEMPORADAS (fechas inclusivas; un rango puede cruzar el año, p. ej. 26 dic → 6 ene).
 *  2. Crea src/temporadas/_<slug>.scss y regístrala en styles.scss.
 *  3. Agrega su caso en temporada.spec.ts.
 *
 * Vista previa en cualquier fecha: /?temporada=navidad (o ?temporada=ninguna para apagarla).
 */
export interface Temporada {
  slug: string;
  nombre: string;
  /** [mes 1-12, día] */
  inicio: readonly [number, number];
  fin: readonly [number, number];
  /** Saludo corto que se muestra en la portada. */
  saludo: string;
}

export const TEMPORADAS: readonly Temporada[] = [
  {
    slug: 'navidad',
    nombre: 'Navidad',
    inicio: [12, 1],
    fin: [12, 25],
    saludo: '¡Feliz Navidad! Que tus posadas se llenen de ponche, piñatas y familia.',
  },
  {
    slug: 'reyes',
    nombre: 'Reyes Magos',
    inicio: [1, 2],
    fin: [1, 6],
    saludo: '¡Feliz Día de Reyes! Que te toque el muñequito… y los tamales del 2 de febrero.',
  },
];

/** Cuándo se pidió «sin temporada» en la vista previa. */
export const SIN_TEMPORADA = 'ninguna';

const clave = (mes: number, dia: number) => mes * 100 + dia;

/** Si la fecha (mes y día, en la hora del dispositivo) cae dentro de la temporada. */
export function enTemporada(t: Temporada, fecha: Date): boolean {
  const hoy = clave(fecha.getMonth() + 1, fecha.getDate());
  const ini = clave(...t.inicio);
  const fin = clave(...t.fin);
  return ini <= fin ? hoy >= ini && hoy <= fin : hoy >= ini || hoy <= fin;
}

/** La temporada vigente en la fecha; si se enciman, gana la primera de la lista. */
export function temporadaDe(fecha: Date, lista: readonly Temporada[] = TEMPORADAS): Temporada | null {
  return lista.find((t) => enTemporada(t, fecha)) ?? null;
}

/**
 * Temporada a mostrar: la de la vista previa (?temporada=slug) si existe, si no la de la fecha.
 * `?temporada=ninguna` apaga los adornos.
 */
export function temporadaActual(fecha: Date, vistaPrevia: string | null, lista = TEMPORADAS): Temporada | null {
  if (vistaPrevia === SIN_TEMPORADA) return null;
  const pedida = vistaPrevia ? lista.find((t) => t.slug === vistaPrevia) : undefined;
  return pedida ?? temporadaDe(fecha, lista);
}

@Injectable({ providedIn: 'root' })
export class TemporadaService {
  readonly actual = signal<Temporada | null>(null);

  constructor() {
    let previa: string | null = null;
    try {
      previa = new URLSearchParams(location.search).get('temporada');
    } catch {
      // Sin location (pruebas): solo cuenta la fecha.
    }
    this.actual.set(temporadaActual(new Date(), previa));
    this.mostrar(true);
  }

  /**
   * Pone (o quita) data-temporada en <html>, que activa la paleta de src/temporadas/.
   * El panel de administración se queda con la paleta normal.
   */
  mostrar(visible: boolean): void {
    const t = this.actual();
    if (t && visible) document.documentElement.dataset['temporada'] = t.slug;
    else delete document.documentElement.dataset['temporada'];
  }
}
