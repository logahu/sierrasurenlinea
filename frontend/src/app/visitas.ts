import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, map, of } from 'rxjs';
import { environment } from '../environments/environment';
import { SesionService } from './admin/sesion';
import { ClienteSesionService } from './cuenta/cliente-sesion';
import { negocioDeRuta, noContar, origenDeEntrada, visitantesDeHoy } from './visitantes';

/**
 * Contador de visitas por página. Cada página se cuenta una vez por sesión del
 * navegador; el total se muestra camuflado como "folio" en el pie de página.
 */
@Injectable({ providedIn: 'root' })
export class VisitasService {
  private readonly http = inject(HttpClient);
  private readonly cliente = inject(ClienteSesionService);
  private readonly equipo = inject(SesionService);
  /** Se lee al abrir el sitio: después el router cambia la dirección. */
  private readonly entrada = origenDeEntrada(location.search, document.referrer, location.hostname);
  /** Negocio de la primera página; undefined mientras no se abre ninguna. */
  private negocioDeEntrada: string | null | undefined;

  /** Total de la página (o null si no se pudo obtener). Nunca falla: el contador no debe estorbar. */
  registrar(ruta: string): Observable<number | null> {
    const negocio = negocioDeRuta(ruta);
    if (this.negocioDeEntrada === undefined) this.negocioDeEntrada = negocio;
    // No se cuentan los probadores, quien tiene abierta la sesión del panel (el dueño y su
    // equipo) ni quien lo pidió en el aviso de privacidad: solo se consulta el total.
    const medir = !this.cliente.cliente()?.probador && !this.equipo.activa() && !noContar();
    const contar = medir && !yaContada(ruta);
    // Los clics en la publicidad (/anuncio/5) y los códigos QR usan este contador, pero no son una página.
    const { visitantes, deshacer } = medir && negocio !== 'anuncio' && !ruta.startsWith('/qr/')
      ? visitantesDeHoy(ruta, this.entrada, this.negocioDeEntrada === negocio)
      : { visitantes: [], deshacer: () => undefined };
    return this.http
      .post<{ total: number }>(`${environment.apiUrl}/visitas`, { ruta, contar, ...(visitantes.length ? { visitantes } : {}) })
      .pipe(
        map((r) => {
          if (contar) marcarContada(ruta);
          return r.total;
        }),
        catchError(() => {
          deshacer();
          return of(null);
        }),
      );
  }
}

/** Ruta de la página a partir de la URL del router: sin query, sin # y sin "/" final. */
export function rutaDeUrl(url: string): string {
  const limpia = url.split(/[?#]/)[0].replace(/\/+$/, '').toLowerCase();
  return limpia === '' ? '/' : limpia;
}

/** /admin y sus pantallas: no se cuentan como visitas. */
export function esRutaDelPanel(ruta: string): boolean {
  return ruta === '/admin' || ruta.startsWith('/admin/');
}

/** El total con apariencia de número de folio interno: SSL-000184. */
export function folio(total: number): string {
  return `SSL-${String(total).padStart(6, '0')}`;
}

// sessionStorage puede no estar disponible (modo privado, vista previa): se ignora.
const clave = (ruta: string) => `ssl:v:${ruta}`;

function yaContada(ruta: string): boolean {
  try {
    return sessionStorage.getItem(clave(ruta)) === '1';
  } catch {
    return false;
  }
}

function marcarContada(ruta: string): void {
  try {
    sessionStorage.setItem(clave(ruta), '1');
  } catch {
    /* sin almacenamiento: se contará en cada carga, no pasa nada */
  }
}
