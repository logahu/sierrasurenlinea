import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import { ChoferBreve, UnidadTaxi } from '../admin/taxis.api';

export type EstadoViaje = 'SOLICITADO' | 'ASIGNADO' | 'LLEGO' | 'A_BORDO' | 'TERMINADO' | 'CANCELADO';
export type QuienEscribe = 'PASAJERO' | 'CHOFER' | 'BASE';

export interface MensajeViaje { id: number; de: QuienEscribe; texto: string; creado: string }

/** Un viaje en taxi tal como lo ven el pasajero, el chofer y la base. */
export interface ViajeTaxi {
  id: number;
  folio: string;
  sitioSlug: string;
  sitio: string;
  color: string;
  telefonoBase: string | null;
  estado: EstadoViaje;
  origen: string;
  origenReferencia: string | null;
  origenLat: number | null;
  origenLng: number | null;
  destino: string;
  destinoReferencia: string | null;
  destinoLat: number | null;
  destinoLng: number | null;
  /** Dónde va el taxi ahora (si su celular comparte la ubicación y es reciente). */
  taxi: { lat: number; lng: number; rumbo: number | null; actualizado: string } | null;
  /** Minutos aprox. del taxi al punto de recogida (asignado) o al destino (a bordo). */
  etaMinutos: number | null;
  distanciaKm: number | null;
  pasajeros: number;
  notas: string | null;
  estimado: number | null;
  cobrado: number | null;
  chofer: ChoferBreve | null;
  unidad: UnidadTaxi | null;
  pasajero: { nombre: string; telefono: string };
  asignadoPor: string | null;
  creado: string;
  asignado: string | null;
  llego: string | null;
  aBordo: string | null;
  terminado: string | null;
  cancelado: string | null;
  canceladoPor: QuienEscribe | null;
  motivoCancelacion: string | null;
  prueba: boolean;
  mensajes: MensajeViaje[];
}

export interface SolicitudViaje {
  origen: string;
  origenReferencia: string | null;
  lat: number | null;
  lng: number | null;
  destino: string;
  destinoReferencia: string | null;
  destinoLat: number | null;
  destinoLng: number | null;
  pasajeros: number;
  notas: string | null;
}

/** Taxis libres ahora y, con la ubicación del pasajero, a cuántos minutos está el más cercano. */
export interface Espera { libres: number; minutos: number | null; distanciaKm: number | null }

export const ESTADOS_VIAJE: Record<EstadoViaje, { texto: string; clase: string }> = {
  SOLICITADO: { texto: 'Buscando chofer', clase: 'ambar' },
  ASIGNADO: { texto: 'Chofer en camino', clase: 'azul' },
  LLEGO: { texto: 'El taxi llegó', clase: 'verde' },
  A_BORDO: { texto: 'En viaje', clase: 'verde' },
  TERMINADO: { texto: 'Terminado', clase: 'gris' },
  CANCELADO: { texto: 'Cancelado', clase: 'rojo' },
};

/** Los pasos que ve el pasajero, en orden. */
export const PASOS_VIAJE: EstadoViaje[] = ['SOLICITADO', 'ASIGNADO', 'LLEGO', 'A_BORDO', 'TERMINADO'];

export function activo(e: EstadoViaje): boolean {
  return e !== 'TERMINADO' && e !== 'CANCELADO';
}

/** Qué tan lejos va el viaje (0 = buscando chofer … 4 = terminado; -1 cancelado). */
export function pasoDe(e: EstadoViaje): number {
  return PASOS_VIAJE.indexOf(e);
}

/** Minutos enteros desde una fecha. */
export function minutosDesde(iso: string, ahora: number): number {
  return Math.max(0, Math.floor((ahora - Date.parse(iso)) / 60_000));
}

/** «Unidad 7 · ABC-123-A · Tsuru · Naranja». */
export function describirUnidad(u: UnidadTaxi | null): string {
  if (!u) return '';
  return ['Unidad ' + u.numero, u.placas, u.modelo, u.color].filter(Boolean).join(' · ');
}

const PUEBLO = 'Miahuatlán de Porfirio Díaz, Oaxaca';

/**
 * Enlaces para que el chofer llegue con Google Maps o Waze: al punto marcado si el pasajero compartió
 * su ubicación; si no, a la colonia (el resto lo da la referencia).
 */
export function enlacesNavegacion(lugar: string, lat?: number | null, lng?: number | null): { google: string; waze: string } {
  if (lat != null && lng != null) {
    return {
      google: `https://www.google.com/maps/dir/?api=1&travelmode=driving&destination=${lat},${lng}`,
      waze: `https://waze.com/ul?ll=${lat},${lng}&navigate=yes`,
    };
  }
  const q = encodeURIComponent(`${lugar}, ${PUEBLO}`);
  return {
    google: `https://www.google.com/maps/dir/?api=1&travelmode=driving&destination=${q}`,
    waze: `https://waze.com/ul?q=${q}&navigate=yes`,
  };
}

/** Respuestas rápidas del chat. */
export const RAPIDOS_PASAJERO = ['Ya voy saliendo', 'Estoy en la esquina', 'Espérame 5 minutos', '¿Dónde vienes?'];
export const RAPIDOS_CHOFER = ['Voy en camino', 'Ya llegué', 'Estoy afuera', 'Llego en 5 minutos'];

/** El pasajero: pide un taxi al sitio, sigue su viaje, escribe y cancela. */
@Injectable({ providedIn: 'root' })
export class ViajesApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/clientes/taxis`;

  pedir(sitio: string, s: SolicitudViaje): Observable<ViajeTaxi> {
    return this.http.post<ViajeTaxi>(`${this.base}/sitios/${encodeURIComponent(sitio)}/viajes`, s);
  }
  espera(sitio: string, punto: { lat: number; lng: number } | null): Observable<Espera> {
    const params: Record<string, number> = punto ? { lat: punto.lat, lng: punto.lng } : {};
    return this.http.get<Espera>(`${this.base}/sitios/${encodeURIComponent(sitio)}/espera`, { params });
  }
  /** Mi viaje en curso; null si no tengo. */
  activo(): Observable<ViajeTaxi | null> {
    return this.http.get<ViajeTaxi | null>(`${this.base}/viajes/activo`);
  }
  ver(id: number): Observable<ViajeTaxi> {
    return this.http.get<ViajeTaxi>(`${this.base}/viajes/${id}`);
  }
  cancelar(id: number, motivo: string | null): Observable<ViajeTaxi> {
    return this.http.post<ViajeTaxi>(`${this.base}/viajes/${id}/cancelar`, { motivo });
  }
  escribir(id: number, texto: string): Observable<ViajeTaxi> {
    return this.http.post<ViajeTaxi>(`${this.base}/viajes/${id}/mensajes`, { texto });
  }
}
