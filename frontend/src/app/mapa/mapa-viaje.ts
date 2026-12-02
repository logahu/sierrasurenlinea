import { Component, DestroyRef, ElementRef, ViewEncapsulation, afterNextRender, effect, inject, input, signal, untracked, viewChild } from '@angular/core';
import type { Map as MapaLeaflet, Marker } from 'leaflet';
import { MIAHUATLAN } from './ubicacion';

/** Algo que se pinta en el mapa del viaje o del sitio. */
export interface Marca {
  /** Estable entre actualizaciones: así el marcador se mueve en lugar de volverse a crear. */
  id: string;
  lat: number;
  lng: number;
  tipo: 'taxi' | 'origen' | 'destino' | 'espera';
  /** Texto corto dentro del taxi (número de unidad) o al pasar el dedo. */
  etiqueta?: string;
  /** Detalle al tocarlo. */
  detalle?: string;
  /** Color del taxi (libre, en viaje, comida…). */
  color?: string;
  /** Ubicación vieja: se pinta en gris. */
  apagado?: boolean;
}

const COLORES = { origen: '#2b8a3e', destino: '#c92a2a', espera: '#f08c00' };

function pin(color: string, letra: string): string {
  return `<svg xmlns="http://www.w3.org/2000/svg" width="30" height="40" viewBox="0 0 34 46" aria-hidden="true">
    <path d="M17 1C8.2 1 1 8.1 1 16.9 1 28.7 17 45 17 45s16-16.3 16-28.1C33 8.1 25.8 1 17 1z" fill="${color}" stroke="#fff" stroke-width="2"/>
    <text x="17" y="22" text-anchor="middle" font-size="14" font-weight="700" fill="#fff" font-family="sans-serif">${letra}</text></svg>`;
}

function escapar(t: string): string {
  return t.replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[c]!);
}

/**
 * Mapa en vivo (OpenStreetMap con Leaflet): el taxi que se acerca, el punto de recogida y el destino;
 * o todos los taxis del sitio para la base. Al cambiar qué se muestra, encuadra todo; si solo se
 * mueven, los marcadores se desplazan sin mover la vista.
 */
@Component({
  selector: 'app-mapa-viaje',
  encapsulation: ViewEncapsulation.None,
  template: `
    <div class="mapa-viaje" [style.height]="alto()">
      <div #lienzo class="mv-lienzo" role="img" [attr.aria-label]="descripcion()"></div>
      @if (fallo()) { <p class="mv-error">No se pudo cargar el mapa.</p> }
    </div>
  `,
  styleUrl: './mapa-viaje.scss',
})
export class MapaViaje {
  readonly marcas = input<Marca[]>([]);
  readonly alto = input('16rem');
  readonly descripcion = input('Mapa del viaje');

  private readonly lienzo = viewChild.required<ElementRef<HTMLDivElement>>('lienzo');
  protected readonly fallo = signal(false);
  private mapa?: MapaLeaflet;
  private L?: typeof import('leaflet');
  private readonly marcadores = new Map<string, Marker>();
  private firma = '';

  constructor() {
    afterNextRender(() => void this.iniciar());
    inject(DestroyRef).onDestroy(() => this.mapa?.remove());
    effect(() => {
      const m = this.marcas();
      untracked(() => this.dibujar(m));
    });
  }

  private async iniciar(): Promise<void> {
    try {
      const modulo = (await import('leaflet')) as typeof import('leaflet') & { default?: typeof import('leaflet') };
      this.L = modulo.default ?? modulo;
      if (typeof this.L.map !== 'function') throw new Error('Leaflet no cargó');
    } catch {
      this.fallo.set(true);
      return;
    }
    this.mapa = this.L.map(this.lienzo().nativeElement, {
      center: [MIAHUATLAN.lat, MIAHUATLAN.lng], zoom: 15, scrollWheelZoom: false, attributionControl: true,
    });
    this.L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a>',
    }).addTo(this.mapa);
    this.dibujar(this.marcas());
  }

  private icono(m: Marca) {
    const L = this.L!;
    if (m.tipo === 'taxi') {
      return L.divIcon({
        className: 'mv-taxi' + (m.apagado ? ' apagado' : ''),
        html: `<span style="--c:${m.color ?? '#1864ab'}">🚕${m.etiqueta ? ' ' + escapar(m.etiqueta) : ''}</span>`,
        iconSize: [56, 32], iconAnchor: [28, 16],
      });
    }
    const letra = m.tipo === 'origen' ? 'A' : m.tipo === 'destino' ? 'B' : '!';
    return L.divIcon({ className: 'mv-pin', html: pin(COLORES[m.tipo], letra), iconSize: [30, 40], iconAnchor: [15, 39] });
  }

  private dibujar(marcas: Marca[]): void {
    const L = this.L;
    if (!L || !this.mapa) return;
    const vistos = new Set<string>();
    for (const m of marcas) {
      vistos.add(m.id);
      let mk = this.marcadores.get(m.id);
      if (!mk) {
        mk = L.marker([m.lat, m.lng], { keyboard: false, zIndexOffset: m.tipo === 'taxi' ? 500 : 0 }).addTo(this.mapa);
        this.marcadores.set(m.id, mk);
      } else {
        mk.setLatLng([m.lat, m.lng]);
      }
      mk.setIcon(this.icono(m));
      const texto = [m.etiqueta && m.tipo !== 'taxi' ? m.etiqueta : null, m.detalle].filter(Boolean).join(' · ');
      if (texto) mk.bindTooltip(escapar(texto)); else mk.unbindTooltip();
    }
    for (const [id, mk] of this.marcadores) {
      if (!vistos.has(id)) {
        mk.remove();
        this.marcadores.delete(id);
      }
    }
    // Encuadra solo cuando cambia qué se muestra (no en cada movimiento del taxi).
    const firma = [...vistos].sort().join('|');
    if (firma !== this.firma) {
      this.firma = firma;
      if (marcas.length === 1) this.mapa.setView([marcas[0].lat, marcas[0].lng], 16);
      else if (marcas.length > 1) this.mapa.fitBounds(L.latLngBounds(marcas.map((m) => [m.lat, m.lng] as [number, number])), { padding: [36, 36], maxZoom: 17 });
    }
  }
}
