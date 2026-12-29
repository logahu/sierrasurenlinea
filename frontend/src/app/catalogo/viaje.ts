import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import { ChoferBreve, UnidadTaxi } from '../admin/taxis/taxis.api';
import type { Punto } from '../mapa/ubicacion';

export type EstadoViaje = 'PROGRAMADO' | 'SOLICITADO' | 'ASIGNADO' | 'LLEGO' | 'A_BORDO' | 'TERMINADO' | 'CANCELADO';
export type QuienEscribe = 'PASAJERO' | 'CHOFER' | 'BASE';

export interface MensajeViaje { id: number; de: QuienEscribe; texto: string; creado: string }

/** Un viaje en taxi tal como lo ven el pasajero, el chofer y la base. */
/** Una alerta SOS mía, mientras está activa. */
export interface AlertaSos { id: number; estado: 'ACTIVA' | 'ATENDIDA' | 'CANCELADA'; creada: string }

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
  /** Recargo nocturno; ya va incluido en {@link estimado}. */
  recargo?: number;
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
  /** Hora pedida (viaje programado); null = ahora. */
  programadoPara: string | null;
  /** La que le puse yo (solo la ve el pasajero). */
  calificacion?: number | null;
  /** Promedio del chofer que va por mí; null con menos de 3 calificaciones. */
  promedioChofer?: Promedio | null;
  /** Mi alerta SOS activa en este viaje (solo la ve quien la activó y la base). */
  sos?: AlertaSos | null;
  /** Lo pidió sin cuenta: su celular no está confirmado. */
  invitado?: boolean;
  /** El pasajero lo canceló a menos de 15 min de la hora. */
  cancelacionTardia: boolean;
  /** Rol de turnos (solo base y chofer): a quién se le ofrece y los segundos que le quedan, o si quedó abierto. */
  oferta?: { chofer: ChoferBreve | null; restan: number | null; abierto: boolean } | null;
}

/** Un viaje mío ya terminado o cancelado, en «Mis viajes». */
export interface ViajePasado {
  id: number;
  folio: string;
  sitio: string;
  estado: 'TERMINADO' | 'CANCELADO';
  fecha: string;
  origen: string;
  origenReferencia: string | null;
  origenLat: number | null;
  origenLng: number | null;
  destino: string;
  destinoReferencia: string | null;
  destinoLat: number | null;
  destinoLng: number | null;
  pasajeros: number;
  /** Lo cobrado, o el precio aproximado si {@code aproximado}. */
  costo: number | null;
  aproximado: boolean;
  chofer: ChoferBreve | null;
  taxi: { numero: string; placas: string | null; modelo: string | null; color: string | null } | null;
  canceladoPor: QuienEscribe | null;
  motivoCancelacion: string | null;
  calificacion: number | null;
  puedeCalificar: boolean;
}
export interface PaginaViajes { viajes: ViajePasado[]; total: number; pagina: number; porPagina: number }

/** «Lo cancelaste tú», «Lo canceló el chofer: no salió»… */
export function textoCancelacion(v: Pick<ViajePasado, 'canceladoPor' | 'motivoCancelacion'>): string {
  const quien = v.canceladoPor === 'PASAJERO' ? 'Lo cancelaste tú' : v.canceladoPor === 'CHOFER' ? 'Lo canceló el chofer'
    : v.canceladoPor === 'BASE' ? 'Lo canceló la base' : 'Se canceló';
  return v.motivoCancelacion ? `${quien}: ${v.motivoCancelacion}` : quien;
}

export interface Promedio { promedio: number; total: number }

export type TipoQueja = 'QUEJA' | 'SUGERENCIA';
export type EstadoQueja = 'NUEVA' | 'EN_REVISION' | 'RESUELTA';
export type AsuntoQueja = 'TRATO' | 'MANEJO' | 'TARIFA' | 'UNIDAD' | 'DEMORA' | 'OTRO';
export const ASUNTOS_QUEJA: Record<AsuntoQueja, string> = {
  TRATO: 'Trato del chofer', MANEJO: 'Forma de manejar', TARIFA: 'Cobro o tarifa', UNIDAD: 'Estado del taxi',
  DEMORA: 'Tardó o no llegó', OTRO: 'Otra cosa',
};
export const ESTADOS_QUEJA: Record<EstadoQueja, string> = { NUEVA: 'Nueva', EN_REVISION: 'En revisión', RESUELTA: 'Resuelta' };

/** Queja o sugerencia con folio. {@code pasajero} y {@code respondio} solo vienen en el panel. */
export interface Queja {
  id: number;
  folio: string;
  sitio: string;
  tipo: TipoQueja;
  asunto: AsuntoQueja;
  texto: string;
  estado: EstadoQueja;
  respuesta: string | null;
  respondio: string | null;
  viaje: string | null;
  nombreChofer: string | null;
  pasajero: { nombre: string; telefono: string } | null;
  prueba: boolean;
  creado: string;
  actualizado: string;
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
  /** ISO; null = ahora. */
  programadoPara: string | null;
}

/** Taxis libres ahora y, con la ubicación del pasajero, a cuántos minutos está el más cercano. */
export interface Espera { libres: number; minutos: number | null; distanciaKm: number | null }

/** Un sitio que muestra sus taxis libres en el mapa del pasajero. */
export interface SitioMapa { slug: string; nombre: string; color: string; libres: number }
/** Taxis libres de un sitio en un mismo cuadro del mapa (ubicación aproximada). */
export interface TaxiLibre { sitio: string; lat: number; lng: number; taxis: number }
/** Mapa de taxis libres: solo aparecen los sitios donde el administrador lo activó. */
export interface Disponibles { sitios: SitioMapa[]; taxis: TaxiLibre[]; metros: number }

/** Marcas del mapa de taxis libres; {@code sitio} vacío = todos los sitios. */
export function marcasLibres(d: Disponibles | null | undefined, sitio: string): {
  id: string; lat: number; lng: number; tipo: 'taxi'; etiqueta?: string; detalle: string; color: string;
}[] {
  if (!d) return [];
  const porSlug = new Map(d.sitios.map((s) => [s.slug, s]));
  return d.taxis
    .filter((t) => !sitio || t.sitio === sitio)
    .map((t) => {
      const s = porSlug.get(t.sitio);
      return {
        id: `${t.sitio}:${t.lat},${t.lng}`,
        lat: t.lat,
        lng: t.lng,
        tipo: 'taxi' as const,
        etiqueta: t.taxis > 1 ? `×${t.taxis}` : undefined,
        detalle: `${s?.nombre ?? t.sitio} · ${t.taxis === 1 ? '1 taxi libre' : t.taxis + ' taxis libres'} por aquí`,
        color: s?.color ?? '#1864ab',
      };
    });
}

export const ESTADOS_VIAJE: Record<EstadoViaje, { texto: string; clase: string }> = {
  PROGRAMADO: { texto: 'Programado', clase: 'azul' },
  SOLICITADO: { texto: 'Buscando chofer', clase: 'ambar' },
  ASIGNADO: { texto: 'Chofer en camino', clase: 'azul' },
  LLEGO: { texto: 'El taxi llegó', clase: 'verde' },
  A_BORDO: { texto: 'En viaje', clase: 'verde' },
  TERMINADO: { texto: 'Terminado', clase: 'gris' },
  CANCELADO: { texto: 'Cancelado', clase: 'rojo' },
};

/** Los pasos que ve el pasajero, en orden. */
export const PASOS_VIAJE: EstadoViaje[] = ['SOLICITADO', 'ASIGNADO', 'LLEGO', 'A_BORDO', 'TERMINADO'];

/** «mar 2 de dic, 05:30» en la hora de Miahuatlán. */
export function cuandoTexto(iso: string): string {
  const f = new Intl.DateTimeFormat('es-MX', {
    weekday: 'short', day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit', hour12: false, timeZone: 'America/Mexico_City',
  });
  return f.format(new Date(iso)).replace(/\./g, '');
}

/** Fecha «2026-12-02» de hoy (u otro día) en Miahuatlán, para los campos de fecha. */
export function fechaLocal(d: Date = new Date()): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Mexico_City' }).format(d);
}

/** Fecha y hora escritas en Miahuatlán (UTC−6 todo el año, sin horario de verano) a ISO. */
export function programadoIso(fecha: string, hora: string): string | null {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(fecha) || !/^\d{2}:\d{2}$/.test(hora)) return null;
  const d = new Date(`${fecha}T${hora}:00-06:00`);
  return Number.isNaN(d.getTime()) ? null : d.toISOString();
}

/**
 * Por qué no se puede programar a esa hora (o null si sí): de 30 min a 7 días y dentro del turno.
 * El servidor revisa lo mismo con el turno real del sitio.
 */
export function problemaHora(iso: string | null, hora: string, ahora: number, inicio = '06:00', fin = '22:00'): string | null {
  if (!iso) return 'Elige el día y la hora.';
  const t = Date.parse(iso);
  if (t < ahora + 30 * 60_000) return 'Pídelo con al menos 30 minutos de anticipación.';
  if (t > ahora + 7 * 86_400_000) return 'Se puede programar hasta con 7 días de anticipación.';
  if (hora < inicio || hora >= fin) return `El sitio da servicio de ${inicio} a ${fin}.`;
  return null;
}

/** Recargo nocturno del sitio: pesos por viaje (0 = no cobra) y su horario «22:00»–«06:00». */
export interface Nocturno { monto: number; inicio: string; fin: string }

/** «21:35» de ahora en Miahuatlán. */
export function horaLocal(ms: number): string {
  return new Intl.DateTimeFormat('en-GB', { timeZone: 'America/Mexico_City', hour: '2-digit', minute: '2-digit' }).format(new Date(ms));
}

/** Lo que se suma a un viaje a esa hora («21:35»); el horario puede cruzar la medianoche. */
export function recargoA(n: Nocturno | null | undefined, hora: string): number {
  if (!n || !n.monto || !/^\d{2}:\d{2}$/.test(hora)) return 0;
  const desde = hora >= n.inicio, hasta = hora < n.fin;
  return (n.inicio < n.fin ? desde && hasta : desde || hasta) ? n.monto : 0;
}

/** «incluye $10 de recargo nocturno» (o «más…» si el viaje no tiene precio aproximado); vacío sin recargo. */
export function notaRecargo(v: Pick<ViajeTaxi, 'estimado' | 'recargo'>): string {
  return v.recargo ? `${v.estimado == null ? 'más' : 'incluye'} $${+v.recargo} de recargo nocturno` : '';
}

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

const CLAVE_INVITADO = 'ssl:viaje-invitado';

/** Clave del viaje que se pidió sin cuenta en este navegador; sin ella no se puede volver a ver. */
export function leerClaveInvitado(): string | null {
  try {
    return localStorage.getItem(CLAVE_INVITADO);
  } catch {
    return null;
  }
}

/** null la borra. */
export function guardarClaveInvitado(clave: string | null): void {
  try {
    if (clave) localStorage.setItem(CLAVE_INVITADO, clave);
    else localStorage.removeItem(CLAVE_INVITADO);
  } catch {
    /* sin almacenamiento: el viaje solo se ve mientras la página siga abierta */
  }
}

/** Qué le falta al invitado para pedir (o null si nada). El servidor revisa lo mismo. */
export function faltaInvitado(nombre: string, telefono: string, acepta: boolean): string | null {
  if (!nombre.trim()) return 'Escribe tu nombre.';
  if (telefono.replace(/\D/g, '').length < 10) return 'Escribe los 10 dígitos de tu celular.';
  if (!acepta) return 'Para pedir, acepta el aviso de privacidad y los términos.';
  return null;
}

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
  /** Recargo nocturno del sitio (público). */
  nocturno(sitio: string): Observable<Nocturno> {
    return this.http.get<Nocturno>(`${environment.apiUrl}/negocios/${encodeURIComponent(sitio)}/taxis/nocturno`);
  }
  /** Taxis libres (aproximados) de los sitios que los muestran en el mapa. */
  disponibles(): Observable<Disponibles> {
    return this.http.get<Disponibles>(`${this.base}/disponibles`);
  }
  /** Mis viajes programados que esperan su hora. */
  programados(): Observable<ViajeTaxi[]> {
    return this.http.get<ViajeTaxi[]>(`${this.base}/viajes/programados`);
  }
  /** Mis viajes terminados y cancelados con ese sitio, del más reciente al más viejo. */
  pasados(sitio: string, pagina: number): Observable<PaginaViajes> {
    return this.http.get<PaginaViajes>(`${this.base}/sitios/${encodeURIComponent(sitio)}/viajes`, { params: { pagina } });
  }
  /** Mi viaje en curso; null si no tengo. */
  activo(): Observable<ViajeTaxi | null> {
    return this.http.get<ViajeTaxi | null>(`${this.base}/viajes/activo`);
  }
  ver(id: number): Observable<ViajeTaxi> {
    return this.http.get<ViajeTaxi>(`${this.base}/viajes/${id}`);
  }
  /** SOS: avisa a la base y al presidente del sitio. Volver a mandarlo actualiza dónde estoy. */
  sos(id: number, p: Punto | null): Observable<ViajeTaxi> {
    return this.http.post<ViajeTaxi>(`${this.base}/viajes/${id}/sos`, p ?? {});
  }
  cancelarSos(id: number): Observable<ViajeTaxi> {
    return this.http.post<ViajeTaxi>(`${this.base}/viajes/${id}/sos/cancelar`, {});
  }
  sosSinCuenta(clave: string, p: Punto | null): Observable<ViajeTaxi> {
    return this.http.post<ViajeTaxi>(`${this.sinCuenta}/viaje/sos`, p ?? {}, this.con(clave));
  }
  cancelarSosSinCuenta(clave: string): Observable<ViajeTaxi> {
    return this.http.post<ViajeTaxi>(`${this.sinCuenta}/viaje/sos/cancelar`, {}, this.con(clave));
  }
  cancelar(id: number, motivo: string | null): Observable<ViajeTaxi> {
    return this.http.post<ViajeTaxi>(`${this.base}/viajes/${id}/cancelar`, { motivo });
  }
  escribir(id: number, texto: string): Observable<ViajeTaxi> {
    return this.http.post<ViajeTaxi>(`${this.base}/viajes/${id}/mensajes`, { texto });
  }

  /** {@code clave}: la del viaje sin cuenta, o null con cuenta. */
  calificar(id: number, clave: string | null, estrellas: number, comentario: string | null): Observable<ViajeTaxi> {
    const c = { estrellas, comentario };
    return clave ? this.http.post<ViajeTaxi>(`${this.sinCuenta}/viaje/calificacion`, c, this.con(clave))
      : this.http.post<ViajeTaxi>(`${this.base}/viajes/${id}/calificacion`, c);
  }
  /** El último viaje terminado sin calificar; null si no hay. */
  porCalificar(): Observable<ViajeTaxi | null> {
    return this.http.get<ViajeTaxi | null>(`${this.base}/viajes/por-calificar`);
  }
  quejas(): Observable<Queja[]> {
    return this.http.get<Queja[]>(`${this.base}/quejas`);
  }
  quejarse(sitio: string, q: { tipo: TipoQueja; asunto: AsuntoQueja; texto: string; viajeId: number | null }): Observable<Queja> {
    return this.http.post<Queja>(`${this.base}/sitios/${encodeURIComponent(sitio)}/quejas`, q);
  }

  // ---- Sin cuenta: la clave del viaje va en la cabecera X-Viaje
  private readonly sinCuenta = `${environment.apiUrl}/taxis/invitado`;
  private con(clave: string) {
    return { headers: new HttpHeaders({ 'X-Viaje': clave }), params: { 'ngsw-bypass': 'true' } };
  }
  /** Si el sitio acepta viajes sin cuenta. */
  aceptaInvitados(sitio: string): Observable<{ activo: boolean }> {
    return this.http.get<{ activo: boolean }>(`${this.sinCuenta}/sitios/${encodeURIComponent(sitio)}`);
  }
  pedirSinCuenta(sitio: string, quien: { nombre: string; telefono: string; acepta: boolean }, viaje: SolicitudViaje):
    Observable<{ clave: string; viaje: ViajeTaxi }> {
    return this.http.post<{ clave: string; viaje: ViajeTaxi }>(`${this.sinCuenta}/sitios/${encodeURIComponent(sitio)}/viajes`, { ...quien, viaje });
  }
  verSinCuenta(clave: string): Observable<ViajeTaxi> {
    return this.http.get<ViajeTaxi>(`${this.sinCuenta}/viaje`, this.con(clave));
  }
  cancelarSinCuenta(clave: string, motivo: string | null): Observable<ViajeTaxi> {
    return this.http.post<ViajeTaxi>(`${this.sinCuenta}/viaje/cancelar`, { motivo }, this.con(clave));
  }
  escribirSinCuenta(clave: string, texto: string): Observable<ViajeTaxi> {
    return this.http.post<ViajeTaxi>(`${this.sinCuenta}/viaje/mensajes`, { texto }, this.con(clave));
  }
  /** Con sesión y el mismo celular: el viaje sin cuenta pasa a la cuenta. */
  sumarInvitado(clave: string): Observable<ViajeTaxi> {
    return this.http.post<ViajeTaxi>(`${this.base}/invitado/sumar`, {}, { headers: { 'X-Viaje': clave } });
  }
}
