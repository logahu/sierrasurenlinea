import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import {
  ConfiguracionLealtad, EdicionLealtad, EdicionRecompensa, MovimientoLealtad, ProgramaLealtad, Recompensa,
  ResumenTarjeta, TarjetaCliente, TarjetaPanel,
} from './lealtad.model';

/** Programa de lealtad en el panel (encargado o administrador). El token lo agrega el interceptor del panel. */
@Injectable({ providedIn: 'root' })
export class LealtadPanelApi {
  private readonly http = inject(HttpClient);
  private url(slug: string, resto = ''): string {
    return `${environment.apiUrl}/admin/negocios/${encodeURIComponent(slug)}/lealtad${resto}`;
  }

  configuracion(slug: string): Observable<ConfiguracionLealtad> {
    return this.http.get<ConfiguracionLealtad>(this.url(slug));
  }

  guardar(slug: string, datos: EdicionLealtad): Observable<ConfiguracionLealtad> {
    return this.http.put<ConfiguracionLealtad>(this.url(slug), datos);
  }

  recompensas(slug: string): Observable<Recompensa[]> {
    return this.http.get<Recompensa[]>(this.url(slug, '/recompensas'));
  }

  crearRecompensa(slug: string, datos: EdicionRecompensa): Observable<Recompensa> {
    return this.http.post<Recompensa>(this.url(slug, '/recompensas'), datos);
  }

  guardarRecompensa(slug: string, id: number, datos: EdicionRecompensa): Observable<Recompensa> {
    return this.http.put<Recompensa>(this.url(slug, `/recompensas/${id}`), datos);
  }

  canjes(slug: string, pendientes = true): Observable<MovimientoLealtad[]> {
    return this.http.get<MovimientoLealtad[]>(this.url(slug, `/canjes?pendientes=${pendientes}`));
  }

  cerrarCanje(slug: string, id: number, estado: 'ENTREGADO' | 'CANCELADO'): Observable<MovimientoLealtad> {
    return this.http.put<MovimientoLealtad>(this.url(slug, `/canjes/${id}`), { estado });
  }

  tarjeta(slug: string, telefono: string): Observable<TarjetaPanel> {
    return this.http.get<TarjetaPanel>(this.url(slug, `/clientes/${encodeURIComponent(telefono)}`));
  }

  servicioGratis(slug: string, telefono: string, folio: string | null): Observable<TarjetaPanel> {
    return this.http.post<TarjetaPanel>(this.url(slug, `/clientes/${encodeURIComponent(telefono)}/gratis`), { folio });
  }

  ajuste(slug: string, telefono: string, puntos: number, sellos: number, motivo: string): Observable<TarjetaPanel> {
    return this.http.post<TarjetaPanel>(this.url(slug, `/clientes/${encodeURIComponent(telefono)}/ajuste`), { puntos, sellos, motivo });
  }
}

/** Programa de lealtad del lado del cliente. */
@Injectable({ providedIn: 'root' })
export class LealtadClienteApi {
  private readonly http = inject(HttpClient);
  private readonly api = environment.apiUrl;

  programa(slug: string): Observable<ProgramaLealtad> {
    return this.http.get<ProgramaLealtad>(`${this.api}/negocios/${encodeURIComponent(slug)}/lealtad`);
  }

  misTarjetas(): Observable<ResumenTarjeta[]> {
    return this.http.get<ResumenTarjeta[]>(`${this.api}/clientes/yo/lealtad`);
  }

  miTarjeta(slug: string): Observable<TarjetaCliente> {
    return this.http.get<TarjetaCliente>(`${this.api}/clientes/yo/lealtad/${encodeURIComponent(slug)}`);
  }

  canjear(slug: string, recompensaId: number): Observable<TarjetaCliente> {
    return this.http.post<TarjetaCliente>(`${this.api}/clientes/yo/lealtad/${encodeURIComponent(slug)}/canjes`, { recompensaId });
  }
}
