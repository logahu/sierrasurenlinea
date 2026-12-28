import { Component, DestroyRef, ElementRef, ViewEncapsulation, afterNextRender, effect, inject, input, signal, untracked, viewChild } from '@angular/core';
import type { LayerGroup, Map as MapaLeaflet, Marker } from 'leaflet';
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

/** Un punto del recorrido del viaje. aBordo: con el pasajero; si no, camino a recogerlo. */
export interface PuntoDeRuta { lat: number; lng: number; aBordo: boolean }

/**
 * Parte el recorrido en tramos seguidos (camino a recoger, a bordo). Cada tramo nuevo empieza donde
 * acabó el anterior, para que la línea no se corte; los de un solo punto no se dibujan.
 */
export function tramosDeRuta(ruta: PuntoDeRuta[]): { aBordo: boolean; puntos: PuntoDeRuta[] }[] {
  const tramos: { aBordo: boolean; puntos: PuntoDeRuta[] }[] = [];
  for (const p of ruta) {
    const actual = tramos[tramos.length - 1];
    if (actual && actual.aBordo === p.aBordo) actual.puntos.push(p);
    else tramos.push({ aBordo: p.aBordo, puntos: actual ? [actual.puntos[actual.puntos.length - 1], p] : [p] });
  }
  return tramos.filter((t) => t.puntos.length > 1);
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
  /** Recorrido a dibujar como línea: punteada hacia la recogida y continua con el pasajero a bordo. */
  readonly ruta = input<PuntoDeRuta[]>([]);
  readonly alto = input('16rem');
  readonly descripcion = input('Mapa del viaje');

  private readonly lienzo = viewChild.required<ElementRef<HTMLDivElement>>('lienzo');
  protected readonly fallo = signal(false);
  private mapa?: MapaLeaflet;
  private L?: typeof import('leaflet');
  private readonly marcadores = new Map<string, Marker>();
  private firma = '';
  private lineas?: LayerGroup;

  constructor() {
    afterNextRender(() => void this.iniciar());
    inject(DestroyRef).onDestroy(() => this.mapa?.remove());
    effect(() => {
      const m = this.marcas();
      this.ruta();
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

  /** Una línea por tramo (antes de subir y a bordo), debajo de los marcadores. */
  private dibujarRuta(ruta: PuntoDeRuta[]): void {
    const L = this.L!;
    if (!this.lineas) this.lineas = L.layerGroup().addTo(this.mapa!);
    this.lineas.clearLayers();
    for (const t of tramosDeRuta(ruta)) {
      L.polyline(t.puntos.map((p) => [p.lat, p.lng] as [number, number]), {
        color: t.aBordo ? '#e8590c' : '#495057', weight: t.aBordo ? 5 : 4, opacity: .85,
        dashArray: t.aBordo ? undefined : '6 8', interactive: false,
      }).addTo(this.lineas);
    }
  }

  private dibujar(marcas: Marca[]): void {
    const L = this.L;
    if (!L || !this.mapa) return;
    const ruta = this.ruta();
    this.dibujarRuta(ruta);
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
    const firma = [...vistos].sort().join('|') + (ruta.length ? '|ruta' : '');
    if (firma !== this.firma) {
      this.firma = firma;
      const puntos = [...marcas, ...ruta].map((m) => [m.lat, m.lng] as [number, number]);
      if (puntos.length === 1) this.mapa.setView(puntos[0], 16);
      else if (puntos.length > 1) this.mapa.fitBounds(L.latLngBounds(puntos), { padding: [36, 36], maxZoom: 17 });
    }
  }
}
