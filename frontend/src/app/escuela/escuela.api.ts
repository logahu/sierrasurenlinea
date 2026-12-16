import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import { MiEscuela, PortalHijo } from './escuela.model';

/** Portal de padres del lado del cliente. El token lo agrega el interceptor del cliente (/clientes/…). */
@Injectable({ providedIn: 'root' })
export class EscuelaClienteApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/clientes/yo/escuela`;

  miEscuela(): Observable<MiEscuela> {
    return this.http.get<MiEscuela>(this.base);
  }

  vincular(codigo: string): Observable<MiEscuela> {
    return this.http.post<MiEscuela>(`${this.base}/vincular`, { codigo });
  }

  hijo(alumno: number): Observable<PortalHijo> {
    return this.http.get<PortalHijo>(`${this.base}/hijos/${alumno}`);
  }

  /** Cobro en línea de los cargos elegidos; al cliente se le manda a /pago/{token}. */
  pagar(alumno: number, cargos: number[]): Observable<{ token: string }> {
    return this.http.post<{ token: string }>(`${this.base}/hijos/${alumno}/pago`, { cargos });
  }

  leido(aviso: number): Observable<void> {
    return this.http.post<void>(`${this.base}/avisos/${aviso}/leido`, {});
  }
}
