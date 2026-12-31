import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import { subirFotoPerfil } from '../../compartido/foto-perfil';
import type { AlertaSos, EstadoViaje, Nocturno, Promedio, Queja, ViajeTaxi } from '../../catalogo/viaje';

/** {@code avatar}: su foto (la que verá el pasajero), un dibujo («avatar:…») o null. */
export interface ChoferBreve { id: number; nombre: string; telefono: string; avatar: string | null }

export type TipoMovimiento = 'LLEGADA' | 'FALTA' | 'COMIDA' | 'PERMISO' | 'OCUPADO' | 'REGRESO' | 'SALIDA';
export type EstadoChofer = 'SIN_LISTA' | 'EN_SERVICIO' | 'OCUPADO' | 'COMIDA' | 'PERMISO' | 'FALTA' | 'TERMINO';

export interface MovimientoDia {
  tipo: TipoMovimiento;
  hora: string;
  motivo: string | null;
  unidad: string | null;
  registradoPor: string | null;
}

/** Cómo va el día del chofer: el estado lo deja su último movimiento. */
export interface EstadoDia {
  estado: EstadoChofer;
  desde: string | null;
  motivo: string | null;
  comidaUsada: boolean;
  /** A qué hora debe regresar de comer (solo en COMIDA). */
  comidaVence: string | null;
  minutosExcedidos: number;
  movimientos: MovimientoDia[];
}

/** Un renglón del pase de lista; sin unidad = se movió hoy pero ya no maneja (p. ej. faltó). */
export interface FilaLista {
  unidad: UnidadTaxi | null;
  chofer: ChoferBreve | null;
  confirmado: boolean;
  dia: EstadoDia | null;
  acciones: TipoMovimiento[];
  /** Folio del viaje que trae en curso. */
  enViaje: string | null;
}

/** Un lugar del rol de turnos; {@code ofrecido}: folio del viaje que está contestando. */
export interface LugarRol {
  lugar: number;
  chofer: ChoferBreve;
  unidad: string | null;
  desde: string;
  ofrecido: string | null;
  restan: number | null;
}
export interface RolSitio { activo: boolean; segundos: number; fila: LugarRol[] }

/** Un punto del recorrido; aBordo: con el pasajero (si no, camino a recogerlo). */
export interface PuntoRuta { lat: number; lng: number; registrado: string; aBordo: boolean }
/** Recorrido de un viaje, para revisarlo en el mapa. kmABordo: null sin puntos a bordo. */
export interface RutaViaje {
  viajeId: number; folio: string; estado: string;
  origenLat: number | null; origenLng: number | null; destinoLat: number | null; destinoLng: number | null;
  puntos: PuntoRuta[]; kmABordo: number | null;
}

/** Una barra del tablero: hora («07»), fecha («2026-12-28») o colonia, y cuántos viajes. */
export interface CuentaTablero { clave: string; viajes: number }
/** Tablero del presidente para un periodo (1, 7 o 30 días). */
export interface TableroSitio {
  sitio: string; dias: number; desde: string; hasta: string; conPruebas: boolean; deprueba: number;
  totales: {
    pedidos: number; terminados: number; cancelados: number; canceladosPasajero: number; canceladosChofer: number;
    canceladosBase: number; cobrado: number; ticketPromedio: number | null; esperaMin: number | null;
    llegadaMin: number | null; sinCuenta: number; programados: number; alertasSos: number;
  };
  porHora: CuentaTablero[]; porDia: CuentaTablero[];
  choferes: { id: number; nombre: string; viajes: number; cobrado: number; estrellas: number | null; calificaciones: number }[];
  origenes: CuentaTablero[]; destinos: CuentaTablero[];
  calidad: { estrellas: number | null; calificaciones: number; quejasAbiertas: number };
}

/** Alerta SOS activa que ven la base y el presidente. lat/lng: dónde va el taxi (o el celular al activarla). */
export interface AlertaPanel {
  id: number; viajeId: number; folio: string; quien: 'PASAJERO' | 'CHOFER'; origen: string; destino: string;
  unidad: string | null; chofer: string | null; telefonoChofer: string | null; pasajero: string; telefonoPasajero: string;
  lat: number | null; lng: number | null; ubicacionDe: string; creada: string;
}

export interface ViajesSitio { activos: ViajeTaxi[]; programados: ViajeTaxi[]; deHoy: ViajeTaxi[]; rol?: RolSitio; sos?: AlertaPanel[] }

/** Calificaciones del sitio: el promedio, el de cada chofer (los más bajos primero) y las recientes. */
export interface Calificaciones {
  sitio: Promedio;
  choferes: { chofer: ChoferBreve; promedio: number; total: number }[];
  recientes: { id: number; viaje: string; nombreChofer: string; estrellas: number; comentario: string | null; creado: string; prueba: boolean }[];
}

/** Un taxi en el mapa de la base; {@code vigente}: ubicación de los últimos 3 min. */
export interface TaxiMapa {
  chofer: ChoferBreve;
  unidad: string | null;
  estado: EstadoChofer;
  enViaje: string | null;
  lat: number;
  lng: number;
  rumbo: number | null;
  actualizado: string;
  vigente: boolean;
}

/** Lo que manda el celular del chofer. */
export interface MiUbicacion { lat: number; lng: number; precision: number | null; rumbo: number | null; velocidad: number | null }
/** El rol para el chofer: su lugar y, si le toca, el viaje que se le ofrece y los segundos para contestar. */
export interface MiRol { activo: boolean; segundos: number; lugar: number | null; total: number; ofrecido: number | null; restan: number | null }
export interface MisViajes { enCurso: ViajeTaxi | null; disponibles: ViajeTaxi[]; puedeTomar: boolean; programados: ViajeTaxi[]; rol?: MiRol;
  /** Mi alerta SOS activa en el viaje en curso (el pasajero no la ve). */
  sos?: AlertaSos | null }

export interface UnidadTaxi {
  id: number;
  numero: string;
  placas: string | null;
  modelo: string | null;
  color: string | null;
  activa: boolean;
  titular: ChoferBreve | null;
}

/** Una unidad hoy: el chofer confirmado o, si nadie lo ha confirmado, el titular sugerido. */
export interface UnidadHoy {
  unidad: UnidadTaxi;
  chofer: ChoferBreve | null;
  confirmado: boolean;
  asignadoPor: string | null;
  actualizado: string | null;
}

export interface ResumenSitio {
  slug: string;
  nombre: string;
  color: string;
  turnoInicio: string;
  turnoFin: string;
  hoy: string;
  enTurno: boolean;
  /** Administrador o presidente: puede cambiar el turno. */
  esPresidente: boolean;
  unidades: number;
  choferes: number;
  conChoferHoy: number;
  unidadesHoy: UnidadHoy[];
  /** Sus taxis libres aparecen (aproximados) en el mapa del pasajero. Solo lo cambia el administrador. */
  mapaPasajero: boolean;
  /** Los viajes se ofrecen por turno, con estos segundos para contestar. */
  rolTurnos: boolean;
  rolSegundos: number;
  nocturno: Nocturno;
  /** Se puede pedir sin cuenta. */
  invitados: boolean;
  /** La base también ve la ruta de los viajes (el presidente y el administrador siempre). */
  rutaBase: boolean;
  /** Quien entró puede ver la ruta de los viajes. */
  veRuta: boolean;
}

export interface ChoferTaxi {
  id: number;
  nombre: string;
  telefono: string;
  activo: boolean;
  licencia: string | null;
  licenciaVence: string | null;
  licenciaVencida: boolean;
  notas: string | null;
  unidadTitular: string | null;
  unidadHoy: string | null;
  dePrueba: boolean;
  avatar: string | null;
}

export interface EdicionUnidad {
  numero: string;
  placas: string | null;
  modelo: string | null;
  color: string | null;
  titularId: number | null;
  activa: boolean;
}

export interface EdicionChofer {
  nombre: string;
  telefono: string;
  licencia: string | null;
  licenciaVence: string | null;
  notas: string | null;
  activo?: boolean;
}

export interface ChoferNuevo { chofer: ChoferTaxi; contrasena: string }

export interface MiTurno {
  sitio: string;
  sitioSlug: string;
  color: string;
  turnoInicio: string;
  turnoFin: string;
  enTurno: boolean;
  hoy: string;
  unidad: UnidadTaxi | null;
  esTitular: boolean;
  asignadoPor: string | null;
  licencia: string | null;
  licenciaVence: string | null;
  licenciaVencida: boolean;
  nombre: string;
  avatar: string | null;
  dia: EstadoDia;
  acciones: TipoMovimiento[];
  minutosComida: number;
  /** Hora de su viaje programado si es en los próximos 60 min. */
  proximoProgramado: string | null;
  /** La app Android está mandando la ubicación: el navegador no hace falta. */
  ubicacionPorApp?: boolean;
  /** Su promedio; null con menos de 3 calificaciones. */
  calificacion?: Promedio | null;
}

/** Panel de un sitio de taxis (administrador, presidente y base) y el turno del chofer. */
@Injectable({ providedIn: 'root' })
export class TaxisApi {
  private readonly http = inject(HttpClient);
  private url(slug: string, resto = ''): string {
    return `${environment.apiUrl}/admin/negocios/${encodeURIComponent(slug)}/taxis${resto}`;
  }

  resumen(slug: string): Observable<ResumenSitio> {
    return this.http.get<ResumenSitio>(this.url(slug));
  }
  /** Solo el administrador. */
  mapaPasajero(slug: string, activo: boolean): Observable<ResumenSitio> {
    return this.http.put<ResumenSitio>(this.url(slug, '/mapa-pasajero'), { activo });
  }
  turno(slug: string, inicio: string, fin: string): Observable<ResumenSitio> {
    return this.http.put<ResumenSitio>(this.url(slug, '/turno'), { inicio, fin });
  }
  /** Rol de turnos: administrador o presidente. */
  configurarRol(slug: string, activo: boolean, segundos: number): Observable<ResumenSitio> {
    return this.http.put<ResumenSitio>(this.url(slug, '/rol'), { activo, segundos });
  }
  /** Pedir sin cuenta: administrador o presidente. */
  rutaBase(slug: string, activo: boolean): Observable<ResumenSitio> {
    return this.http.put<ResumenSitio>(this.url(slug, '/ruta-base'), { activo });
  }
  invitados(slug: string, activo: boolean): Observable<ResumenSitio> {
    return this.http.put<ResumenSitio>(this.url(slug, '/invitados'), { activo });
  }
  /** Recargo nocturno: administrador o presidente. */
  configurarNocturno(slug: string, n: Nocturno): Observable<ResumenSitio> {
    return this.http.put<ResumenSitio>(this.url(slug, '/nocturno'), n);
  }
  moverEnRol(slug: string, choferId: number, lugar: number): Observable<ViajesSitio> {
    return this.http.put<ViajesSitio>(this.url(slug, `/rol/${choferId}`), { lugar });
  }
  unidades(slug: string): Observable<UnidadTaxi[]> {
    return this.http.get<UnidadTaxi[]>(this.url(slug, '/unidades'));
  }
  crearUnidad(slug: string, u: EdicionUnidad): Observable<UnidadTaxi> {
    return this.http.post<UnidadTaxi>(this.url(slug, '/unidades'), u);
  }
  editarUnidad(slug: string, id: number, u: EdicionUnidad): Observable<UnidadTaxi> {
    return this.http.put<UnidadTaxi>(this.url(slug, `/unidades/${id}`), u);
  }
  choferes(slug: string): Observable<ChoferTaxi[]> {
    return this.http.get<ChoferTaxi[]>(this.url(slug, '/choferes'));
  }
  crearChofer(slug: string, c: EdicionChofer): Observable<ChoferNuevo> {
    return this.http.post<ChoferNuevo>(this.url(slug, '/choferes'), c);
  }
  editarChofer(slug: string, id: number, c: EdicionChofer): Observable<ChoferTaxi> {
    return this.http.put<ChoferTaxi>(this.url(slug, `/choferes/${id}`), c);
  }
  contrasenaChofer(slug: string, id: number): Observable<ChoferNuevo> {
    return this.http.post<ChoferNuevo>(this.url(slug, `/choferes/${id}/contrasena`), {});
  }
  asignar(slug: string, unidadId: number, choferId: number | null): Observable<UnidadHoy[]> {
    return this.http.put<UnidadHoy[]>(this.url(slug, `/hoy/${unidadId}`), { choferId });
  }
  lista(slug: string): Observable<FilaLista[]> {
    return this.http.get<FilaLista[]>(this.url(slug, '/lista'));
  }
  marcar(slug: string, choferId: number, tipo: TipoMovimiento, motivo: string | null = null): Observable<FilaLista[]> {
    return this.http.post<FilaLista[]>(this.url(slug, `/lista/${choferId}`), { tipo, motivo });
  }
  /** Sube la foto del chofer (recortada y comprimida) y la deja guardada. */
  async subirFoto(slug: string, choferId: number, archivo: File): Promise<ChoferTaxi> {
    const url = await subirFotoPerfil(this.http, this.url(slug, `/choferes/${choferId}/foto`), archivo);
    return firstValueFrom(this.guardarFoto(slug, choferId, url));
  }
  guardarFoto(slug: string, choferId: number, avatar: string | null): Observable<ChoferTaxi> {
    return this.http.put<ChoferTaxi>(this.url(slug, `/choferes/${choferId}/foto`), { avatar });
  }
  viajes(slug: string): Observable<ViajesSitio> {
    return this.http.get<ViajesSitio>(this.url(slug, '/viajes'));
  }
  asignarViaje(slug: string, id: number, choferId: number): Observable<ViajesSitio> {
    return this.http.put<ViajesSitio>(this.url(slug, `/viajes/${id}/chofer`), { choferId });
  }
  /** Reserva (o quita con null) el chofer de un viaje programado. */
  reservarViaje(slug: string, id: number, choferId: number | null): Observable<ViajesSitio> {
    return this.http.put<ViajesSitio>(this.url(slug, `/viajes/${id}/reserva`), { choferId });
  }
  cancelarViaje(slug: string, id: number, motivo: string): Observable<ViajesSitio> {
    return this.http.post<ViajesSitio>(this.url(slug, `/viajes/${id}/cancelar`), { motivo });
  }
  tablero(slug: string, dias: number, pruebas: boolean): Observable<TableroSitio> {
    return this.http.get<TableroSitio>(this.url(slug, '/tablero'), { params: { dias, pruebas } });
  }
  /** Recorrido del viaje (camino a recoger y trayecto a bordo). */
  ruta(slug: string, id: number): Observable<RutaViaje> {
    return this.http.get<RutaViaje>(this.url(slug, `/viajes/${id}/ruta`));
  }
  escribirViaje(slug: string, id: number, texto: string): Observable<ViajesSitio> {
    return this.http.post<ViajesSitio>(this.url(slug, `/viajes/${id}/mensajes`), { texto });
  }

  /** Quejas y calificaciones: administrador o presidente. */
  quejas(slug: string): Observable<Queja[]> {
    return this.http.get<Queja[]>(this.url(slug, '/quejas'));
  }
  responderQueja(slug: string, id: number, estado: 'EN_REVISION' | 'RESUELTA', respuesta: string | null): Observable<Queja[]> {
    return this.http.put<Queja[]>(this.url(slug, `/quejas/${id}`), { estado, respuesta });
  }
  calificaciones(slug: string): Observable<Calificaciones> {
    return this.http.get<Calificaciones>(this.url(slug, '/calificaciones'));
  }

  mapa(slug: string): Observable<TaxiMapa[]> {
    return this.http.get<TaxiMapa[]>(this.url(slug, '/mapa'));
  }

  // Chofer
  enviarUbicacion(u: MiUbicacion): Observable<void> {
    return this.http.post<void>(`${environment.apiUrl}/chofer/ubicacion`, u);
  }
  dejarDeCompartir(): Observable<void> {
    return this.http.delete<void>(`${environment.apiUrl}/chofer/ubicacion`);
  }
  misViajes(): Observable<MisViajes> {
    return this.http.get<MisViajes>(`${environment.apiUrl}/chofer/viajes`);
  }
  tomar(id: number): Observable<MisViajes> {
    return this.http.post<MisViajes>(`${environment.apiUrl}/chofer/viajes/${id}/tomar`, {});
  }
  rechazar(id: number): Observable<MisViajes> {
    return this.http.post<MisViajes>(`${environment.apiUrl}/chofer/viajes/${id}/rechazar`, {});
  }
  avanzar(id: number, estado: EstadoViaje, cobrado: number | null = null): Observable<MisViajes> {
    return this.http.post<MisViajes>(`${environment.apiUrl}/chofer/viajes/${id}/estado`, { estado, cobrado });
  }
  soltar(id: number, motivo: string): Observable<MisViajes> {
    return this.http.post<MisViajes>(`${environment.apiUrl}/chofer/viajes/${id}/soltar`, { motivo });
  }
  noSePresento(id: number, motivo: string): Observable<MisViajes> {
    return this.http.post<MisViajes>(`${environment.apiUrl}/chofer/viajes/${id}/cancelar`, { motivo });
  }
  /** SOS del chofer: avisa a la base y al presidente; el pasajero no se entera. */
  sosChofer(id: number): Observable<MisViajes> {
    return this.http.post<MisViajes>(`${environment.apiUrl}/chofer/viajes/${id}/sos`, {});
  }
  cancelarSosChofer(id: number): Observable<MisViajes> {
    return this.http.post<MisViajes>(`${environment.apiUrl}/chofer/viajes/${id}/sos/cancelar`, {});
  }
  /** La base o el presidente dan por atendida la alerta; devuelve las que siguen activas. */
  atenderSos(slug: string, id: number, nota: string): Observable<AlertaPanel[]> {
    return this.http.put<AlertaPanel[]>(this.url(slug, `/sos/${id}`), { nota });
  }
  escribirComoChofer(id: number, texto: string): Observable<MisViajes> {
    return this.http.post<MisViajes>(`${environment.apiUrl}/chofer/viajes/${id}/mensajes`, { texto });
  }
  miTurno(): Observable<MiTurno> {
    return this.http.get<MiTurno>(`${environment.apiUrl}/chofer/hoy`);
  }
  /** Cómo le salió el servicio por el que está ocupado (opcional). */
  motivoOcupado(motivo: string): Observable<MiTurno> {
    return this.http.put<MiTurno>(`${environment.apiUrl}/chofer/ocupado`, { motivo });
  }
  /** El chofer: ocupado, comida, permiso (con motivo), regreso o fin de turno. */
  miEstado(tipo: TipoMovimiento, motivo: string | null = null): Observable<MiTurno> {
    return this.http.post<MiTurno>(`${environment.apiUrl}/chofer/estado`, { tipo, motivo });
  }
}
