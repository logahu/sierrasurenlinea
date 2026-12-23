import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { environment } from '../../environments/environment';

/**
 * Temporadas del sitio (Navidad, Reyes, 14 de febrero…): cambian la paleta y agregan adornos
 * en la barra y la portada. Los estilos viven en src/temporadas/; aquí solo el calendario.
 *
 * Para agregar una temporada:
 *  1. Súmala a TEMPORADAS (fechas inclusivas; un rango puede cruzar el año, p. ej. 26 dic → 6 ene).
 *  2. Crea src/temporadas/_<slug>.scss y regístrala en styles.scss.
 *  3. Agrega su caso en temporada.spec.ts.
 *
 * Vista previa en cualquier fecha: /?temporada=navidad (o ?temporada=ninguna para apagarla),
 * y de una paleta: /?paleta=anil.
 *
 * Qué se muestra lo decide el panel («Tema del sitio», GET /api/sitio/tema): automático por
 * calendario, una temporada fija, una paleta o normal. Mientras el servidor despierta se usa el
 * último tema recibido (guardado en este navegador) o, si no hay, este calendario.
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

/** Paletas sin época que el sitio sabe pintar (src/paletas/); las mismas que en el backend. */
export const PALETAS: readonly string[] = ['cempasuchil', 'anil', 'mezcal', 'barro'];

/** Lo que responde GET /api/sitio/tema. */
export interface TemaHoy {
  modo: 'AUTOMATICO' | 'FIJO' | 'PALETA' | 'NORMAL';
  temporada: { slug: string; nombre: string; saludo: string } | null;
  paleta: string | null;
}

/** Lo que se muestra: una temporada (con su saludo) o una paleta, nunca las dos. */
export interface TemaVisible {
  temporada: Temporada | null;
  paleta: string | null;
}

/**
 * Traduce la respuesta del servidor a lo que este sitio sabe pintar: una temporada o paleta que
 * esta versión no conoce se ignora (por ejemplo, si el panel es más nuevo que el sitio en caché).
 */
export function temaDeServidor(r: TemaHoy, lista = TEMPORADAS): TemaVisible {
  const base = r.temporada ? lista.find((t) => t.slug === r.temporada!.slug) : undefined;
  return {
    temporada: base ? { ...base, nombre: r.temporada!.nombre, saludo: r.temporada!.saludo || base.saludo } : null,
    paleta: !base && r.paleta && PALETAS.includes(r.paleta) ? r.paleta : null,
  };
}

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

const CLAVE_CACHE = 'ssl-tema';

@Injectable({ providedIn: 'root' })
export class TemporadaService {
  private readonly http = inject(HttpClient);
  readonly actual = signal<Temporada | null>(null);
  readonly paleta = signal<string | null>(null);
  private visible = true;

  constructor() {
    let previa: string | null = null;
    let paletaPrevia: string | null = null;
    try {
      const q = new URLSearchParams(location.search);
      previa = q.get('temporada');
      paletaPrevia = q.get('paleta');
    } catch {
      // Sin location (pruebas): solo cuenta la fecha.
    }
    if (paletaPrevia && PALETAS.includes(paletaPrevia)) {
      this.aplicar({ temporada: null, paleta: paletaPrevia });
      return;
    }
    if (previa) {
      this.aplicar({ temporada: temporadaActual(new Date(), previa), paleta: null });
      return;
    }
    // Primero lo último que dijo el servidor (o el calendario), luego lo que diga hoy.
    this.aplicar(leerCache() ?? { temporada: temporadaDe(new Date()), paleta: null });
    this.http.get<TemaHoy>(`${environment.apiUrl}/sitio/tema`).subscribe({
      next: (r) => {
        const t = temaDeServidor(r);
        this.aplicar(t);
        guardarCache(t);
      },
      error: () => {
        // Sin servidor se queda lo que ya se mostró.
      },
    });
  }

  /**
   * Pone (o quita) data-temporada o data-paleta en <html>, que activan los colores de
   * src/temporadas/ y src/paletas/. El panel de administración se queda con la paleta normal.
   */
  mostrar(visible: boolean): void {
    this.visible = visible;
    const raiz = document.documentElement.dataset;
    const t = this.actual();
    const p = this.paleta();
    if (t && visible) raiz['temporada'] = t.slug;
    else delete raiz['temporada'];
    if (p && visible) raiz['paleta'] = p;
    else delete raiz['paleta'];
  }

  private aplicar(t: TemaVisible): void {
    this.actual.set(t.temporada);
    this.paleta.set(t.temporada ? null : t.paleta);
    this.mostrar(this.visible);
  }
}

function leerCache(): TemaVisible | null {
  try {
    const c = JSON.parse(localStorage.getItem(CLAVE_CACHE) ?? 'null') as { temporada?: string; saludo?: string; paleta?: string } | null;
    if (!c) return null;
    const base = TEMPORADAS.find((t) => t.slug === c.temporada);
    return {
      temporada: base ? { ...base, saludo: c.saludo || base.saludo } : null,
      paleta: !base && c.paleta && PALETAS.includes(c.paleta) ? c.paleta : null,
    };
  } catch {
    return null;
  }
}

function guardarCache(t: TemaVisible): void {
  try {
    localStorage.setItem(
      CLAVE_CACHE,
      JSON.stringify({ temporada: t.temporada?.slug ?? null, saludo: t.temporada?.saludo ?? null, paleta: t.paleta }),
    );
  } catch {
    // Sin almacenamiento (modo privado): no pasa nada, la próxima vez se vuelve a pedir.
  }
}
