import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';

export interface ChoferBreve { id: number; nombre: string; telefono: string }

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
  turno(slug: string, inicio: string, fin: string): Observable<ResumenSitio> {
    return this.http.put<ResumenSitio>(this.url(slug, '/turno'), { inicio, fin });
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
  miTurno(): Observable<MiTurno> {
    return this.http.get<MiTurno>(`${environment.apiUrl}/chofer/hoy`);
  }
}
