/**
 * Visitantes por día y de dónde llegan, sin identificar a nadie: el navegador recuerda
 * la fecha de su última visita al sitio y a cada negocio, y al servidor solo le manda
 * «hace N días» y el origen.
 */

/** Los mismos que acepta el backend (VisitanteDia.ORIGENES). */
export type Origen =
  | 'facebook' | 'instagram' | 'whatsapp' | 'tiktok' | 'google' | 'qr' | 'app' | 'ssl' | 'otro' | 'directo';

export interface Visitante {
  ambito: string;
  diasDesde: number;
  origen: Origen;
}

const CLAVE = 'ssl:visitante';
const CLAVE_NO_CONTAR = 'ssl:no-contar';
const TOPE_DIAS = 90;
const SITIO = '/';
/** Los que se pueden poner en un enlace: sierrasurenlinea.com.mx/negocio?de=whatsapp */
const ETIQUETAS: readonly Origen[] = ['facebook', 'instagram', 'whatsapp', 'tiktok', 'google', 'qr'];

/** De dónde llegó a la primera página: la etiqueta del enlace o, si no trae, la página anterior. */
export function origenDeEntrada(busqueda: string, anterior: string, anfitrion: string): Origen {
  const q = new URLSearchParams(busqueda);
  const de = q.get('de')?.toLowerCase() as Origen | undefined;
  if (de && ETIQUETAS.includes(de)) return de;
  if (q.get('origen') === 'app') return 'app';
  // Las apps de Android llegan como android-app://paquete/
  const host = /^(?:https?|android-app):\/\/([^/:?#]+)/i.exec(anterior)?.[1].toLowerCase() ?? '';
  if (host && host !== anfitrion) {
    if (host.startsWith('mx.com.sierrasurenlinea.')) return 'app';
    if (es(host, 'facebook.com') || es(host, 'fb.com') || host.startsWith('com.facebook.')) return 'facebook';
    if (es(host, 'instagram.com') || host === 'com.instagram.android') return 'instagram';
    if (es(host, 'whatsapp.com') || es(host, 'wa.me') || host.startsWith('com.whatsapp')) return 'whatsapp';
    if (es(host, 'tiktok.com')) return 'tiktok';
    if (/^(www\.)?google\.[a-z.]+$/.test(host) || host === 'com.google.android.googlequicksearchbox') return 'google';
    return 'otro';
  }
  // Facebook agrega fbclid a los enlaces aunque no diga la página anterior.
  return q.has('fbclid') ? 'facebook' : 'directo';
}

function es(host: string, dominio: string): boolean {
  return host === dominio || host.endsWith(`.${dominio}`);
}

/** El primer segmento de la ruta (en /qr/{negocio}/…, el segundo). Si no es un negocio, el servidor lo ignora. */
export function negocioDeRuta(ruta: string): string | null {
  const partes = ruta.split('/');
  return partes[partes[1] === 'qr' ? 2 : 1] || null;
}

/** Hoy en México, como "2026-12-23" (el día se cuenta igual en el servidor). */
export function hoyEnMexico(ahora = new Date()): string {
  return new Intl.DateTimeFormat('en-CA', {
    timeZone: 'America/Mexico_City', year: 'numeric', month: '2-digit', day: '2-digit',
  }).format(ahora);
}

/**
 * A quién hay que contar hoy en esta ruta. Los deja anotados de una vez, para que cambiar de
 * página antes de que responda el servidor no los cuente dos veces; `deshacer` lo revierte si falla.
 */
export function visitantesDeHoy(ruta: string, entrada: Origen, entroPorEsteNegocio: boolean, hoy = hoyEnMexico()):
  { visitantes: Visitante[]; deshacer: () => void } {
  const nada = { visitantes: [], deshacer: () => undefined };
  if (noContar()) return nada;
  const fechas = leer();
  if (!fechas) return nada;
  const negocio = negocioDeRuta(ruta);
  const visitantes: Visitante[] = [];
  const antes: Record<string, string | undefined> = {};
  for (const ambito of negocio ? [SITIO, negocio] : [SITIO]) {
    if (fechas[ambito] === hoy) continue;
    antes[ambito] = fechas[ambito];
    visitantes.push({
      ambito,
      diasDesde: diasEntre(fechas[ambito], hoy),
      origen: ambito === SITIO || entroPorEsteNegocio ? entrada : 'ssl',
    });
    fechas[ambito] = hoy;
  }
  // Si no se puede guardar, no se cuenta: contaría otra vez en cada página.
  if (!visitantes.length || !guardar(fechas, hoy)) return nada;
  return {
    visitantes,
    deshacer: () => {
      const actuales = leer();
      if (!actuales || noContar()) return;
      for (const [ambito, fecha] of Object.entries(antes)) {
        if (fecha) actuales[ambito] = fecha;
        else delete actuales[ambito];
      }
      guardar(actuales, hoy);
    },
  };
}

/** Días desde la visita anterior: de 1 a 90 (90 = primera vez, o hace más). */
function diasEntre(anterior: string | undefined, hoy: string): number {
  const dias = anterior ? Math.round((Date.parse(hoy) - Date.parse(anterior)) / 86_400_000) : TOPE_DIAS;
  return Number.isFinite(dias) ? Math.min(TOPE_DIAS, Math.max(1, dias)) : TOPE_DIAS;
}

/** «No contar mis visitas», en el aviso de privacidad. */
export function noContar(): boolean {
  try {
    return localStorage.getItem(CLAVE_NO_CONTAR) === '1';
  } catch {
    return false;
  }
}

/** Al activarlo también borra las fechas guardadas. Devuelve cómo quedó. */
export function cambiarNoContar(activo: boolean): boolean {
  try {
    if (activo) {
      localStorage.setItem(CLAVE_NO_CONTAR, '1');
      localStorage.removeItem(CLAVE);
    } else {
      localStorage.removeItem(CLAVE_NO_CONTAR);
    }
  } catch {
    /* sin almacenamiento: no hay fechas que borrar */
  }
  return noContar();
}

/** Fechas por ámbito, o null si el navegador no deja guardar. */
function leer(): Record<string, string> | null {
  let crudo: string | null;
  try {
    crudo = localStorage.getItem(CLAVE);
  } catch {
    return null;
  }
  try {
    const v: unknown = JSON.parse(crudo ?? '{}');
    return v && typeof v === 'object' && !Array.isArray(v) ? (v as Record<string, string>) : {};
  } catch {
    return {};
  }
}

function guardar(fechas: Record<string, string>, hoy: string): boolean {
  // Lo de hace 90 días o más ya no cambia la cuenta: se borra.
  const vigentes = Object.fromEntries(Object.entries(fechas).filter(([, f]) => diasEntre(f, hoy) < TOPE_DIAS));
  try {
    localStorage.setItem(CLAVE, JSON.stringify(vigentes));
    return true;
  } catch {
    return false;
  }
}
