import { DestroyRef, ElementRef, Injectable, inject } from '@angular/core';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';

/** Ids de YouTube: 11 letras, números, «-» o «_». El backend ya los valida; aquí se revisa otra vez. */
const ID = /^[A-Za-z0-9_-]{11}$/;

export function esIdYoutube(id: string | null | undefined): id is string {
  return !!id && ID.test(id);
}

/** Portada del video (la sirve YouTube). */
export function miniaturaYoutube(id: string, calidad: 'hq' | 'maxres' = 'hq'): string {
  return `https://i.ytimg.com/vi/${id}/${calidad}default.jpg`;
}

/**
 * Dirección para el iframe en youtube-nocookie (no deja cookies hasta que se reproduce).
 * Solo se arma con ids válidos, así que es seguro marcarla como confiable.
 */
@Injectable({ providedIn: 'root' })
export class VideosYoutube {
  private readonly sanitizer = inject(DomSanitizer);

  embed(id: string, opciones: Record<string, string | number>): SafeResourceUrl | null {
    if (!esIdYoutube(id)) return null;
    const q = new URLSearchParams({ rel: '0', playsinline: '1', modestbranding: '1', ...stringify(opciones) });
    return this.sanitizer.bypassSecurityTrustResourceUrl(`https://www.youtube-nocookie.com/embed/${id}?${q}`);
  }
}

function stringify(o: Record<string, string | number>): Record<string, string> {
  return Object.fromEntries(Object.entries(o).map(([k, v]) => [k, String(v)]));
}

/**
 * Repite un fragmento (inicio–fin) de un iframe de YouTube con enablejsapi=1. YouTube no repite
 * desde «start» con loop=1, así que se escucha su estado por postMessage y, al terminar el
 * fragmento, se regresa al inicio.
 */
export function repetirFragmento(iframe: ElementRef<HTMLIFrameElement>, inicio: number, destroy: DestroyRef): void {
  const enviar = (msg: object) =>
    iframe.nativeElement.contentWindow?.postMessage(JSON.stringify(msg), 'https://www.youtube-nocookie.com');
  const alCargar = () => enviar({ event: 'listening', id: 'fragmento' });
  const alMensaje = (e: MessageEvent) => {
    if (e.source !== iframe.nativeElement.contentWindow || typeof e.data !== 'string') return;
    let datos: { event?: string; info?: number | { playerState?: number } };
    try {
      datos = JSON.parse(e.data);
    } catch {
      return;
    }
    const estado =
      datos.event === 'onStateChange' ? datos.info : typeof datos.info === 'object' ? datos.info?.playerState : undefined;
    if (estado === 0) {
      enviar({ event: 'command', func: 'seekTo', args: [inicio, true] });
      enviar({ event: 'command', func: 'playVideo', args: [] });
    }
  };
  iframe.nativeElement.addEventListener('load', alCargar);
  window.addEventListener('message', alMensaje);
  destroy.onDestroy(() => {
    iframe.nativeElement.removeEventListener('load', alCargar);
    window.removeEventListener('message', alMensaje);
  });
}
