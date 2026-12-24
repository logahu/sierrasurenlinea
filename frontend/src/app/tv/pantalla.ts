import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { DestroyRef, Signal, computed, inject, signal } from '@angular/core';
import { environment } from '../../environments/environment';
import { mensajeDeError } from '../admin/autorizacion';

const SIN_CONEXION = 15_000;

export interface Pantalla<T> {
  datos: Signal<T | null>;
  /** El enlace se canceló: ya no se consulta. */
  cancelada: Signal<string | null>;
  /** Lo que se ve es lo último que se recibió. */
  sinConexion: Signal<boolean>;
  /** Hora de México según el servidor («2026-12-23T10:30:05»): la de la TV puede estar mal puesta. */
  ahora: Signal<string>;
  /** Segundos desde que llegaron los datos. */
  desdeDatos: Signal<number>;
}

/**
 * Mantiene al día una pantalla de TV: consulta cada tanto (`cada` dice cuántos segundos según lo que
 * llegó), sigue mostrando lo último si se va el internet y evita que la TV se apague. Se recarga sola
 * al cambiar el día, para tomar la versión nueva del sitio. Se llama en un contexto de inyección.
 */
export function pantallaTv<T extends { ahora: string }>(ruta: () => string, cada: (datos: T) => number): Pantalla<T> {
  const http = inject(HttpClient);
  const datos = signal<T | null>(null);
  const cancelada = signal<string | null>(null);
  const sinConexion = signal(false);
  const tic = signal(Date.now());
  /** Reloj del servidor (como si fuera UTC) menos el de la TV, y cuándo llegaron los datos. */
  const desfase = signal(0);
  const llegaron = signal(Date.now());
  const ahora = computed(() => new Date(tic() + desfase()).toISOString().slice(0, 19));
  let espera: ReturnType<typeof setTimeout> | undefined;
  let viva = true;

  const consultar = () => {
    // ngsw-bypass: que el service worker no conteste con datos guardados como si fueran de ahora.
    http.get<T>(`${environment.apiUrl}/pantalla/${ruta()}`, { params: { 'ngsw-bypass': 'true' } }).subscribe({
      next: (d) => {
        if (!viva) return;
        if (datos() && datos()!.ahora.slice(0, 10) !== d.ahora.slice(0, 10)) location.reload();
        const local = Date.now();
        desfase.set(Date.parse(`${d.ahora.slice(0, 19)}Z`) - local);
        llegaron.set(local);
        tic.set(local);
        datos.set(d);
        sinConexion.set(false);
        espera = setTimeout(consultar, cada(d) * 1000);
      },
      error: (e: HttpErrorResponse) => {
        if (!viva) return;
        if (e.status === 410) {
          cancelada.set(mensajeDeError(e));
          datos.set(null);
          return;
        }
        sinConexion.set(true);
        espera = setTimeout(consultar, SIN_CONEXION);
      },
    });
  };
  setTimeout(() => viva && consultar());
  const reloj = setInterval(() => tic.set(Date.now()), 1000);

  // Que la TV no se apague (donde el navegador lo permite); se pierde al cambiar de pestaña.
  const despierta = () => {
    if (document.visibilityState !== 'visible') return;
    const wl = (navigator as Navigator & { wakeLock?: { request(t: 'screen'): Promise<unknown> } }).wakeLock;
    void wl?.request('screen').catch(() => undefined);
  };
  despierta();
  document.addEventListener('visibilitychange', despierta);

  inject(DestroyRef).onDestroy(() => {
    viva = false;
    clearTimeout(espera);
    clearInterval(reloj);
    document.removeEventListener('visibilitychange', despierta);
  });
  return {
    datos, cancelada, sinConexion, ahora,
    desdeDatos: computed(() => Math.max(0, Math.floor((tic() - llegaron()) / 1000))),
  };
}

/** «miércoles 23 de diciembre» de «2026-12-23T…». */
export function diaLegible(ahora: string): string {
  return new Date(`${ahora.slice(0, 10)}T12:00:00`).toLocaleDateString('es-MX', { weekday: 'long', day: 'numeric', month: 'long' });
}

/** Estilos comunes: todo en em sobre una letra que crece con la TV, y colores fijos para verse de lejos. */
export const ESTILOS_TV = `
  :host { display: block; min-height: 100vh; box-sizing: border-box; padding: 1.2em 1.5em; font-size: clamp(14px, 1.35vw, 44px);
          background: #14100e; color: #f7f0e8; }
  .cabeza { display: flex; align-items: center; gap: .9em; margin: 0 0 1em; }
  .cabeza i { flex: none; width: 2.6em; height: 2.6em; border-radius: .7em; display: grid; place-items: center; background: #2f6b4f; color: #fff;
              font: 700 1.1em var(--font-display); }
  .cabeza h1 { margin: 0; font-size: 2em; line-height: 1.05; color: #fff; }
  .cabeza p { margin: .15em 0 0; font-size: 1.05em; color: #cbbfb3; }
  .cabeza p::first-letter { text-transform: uppercase; }
  .reloj { margin-left: auto; font: 700 3.2em/1 var(--font-display); font-variant-numeric: tabular-nums; color: #fff; white-space: nowrap; }
  .reloj small { font-size: .45em; margin-left: .2em; }
  .sin { margin: 0 0 .8em; padding: .5em .9em; border-radius: .6em; background: #5a3b00; color: #ffe2a8; font-weight: 700; }
  .centro { display: grid; place-content: center; justify-items: center; gap: .6em; min-height: 70vh; text-align: center; }
  .centro h1, .centro h2 { margin: 0; font-size: 2.2em; color: #fff; }
  .centro p { margin: 0; font-size: 1.2em; color: #cbbfb3; max-width: 34em; }
  .caja { background: #211a17; border: 1px solid #3a302b; border-radius: .9em; padding: .9em 1em; min-width: 0; }
  .caja > h2 { margin: 0 0 .6em; font-size: 1.25em; color: #fff; }
  .chip { display: inline-block; padding: .12em .65em; border-radius: 99px; font-weight: 700; font-size: .85em; white-space: nowrap; background: #3a302b; color: #f7f0e8; }
  .chip.verde { background: #1d5b3c; color: #d6ffe6; } .chip.azul { background: #1f4a80; color: #dcebff; }
  .chip.ambar { background: #6b4700; color: #ffe2a8; } .chip.rojo { background: #8f1f1f; color: #ffe0dc; }
  @media (max-width: 40rem) { :host { padding: 1em; } .reloj { font-size: 2em; } .cabeza h1 { font-size: 1.5em; } }
`;
