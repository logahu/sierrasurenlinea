import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  Adeudo, AlumnoDetalle, AlumnoResumen, Beca, Ciclo, Concepto, EdicionAlumno, EdicionCiclo, EdicionConcepto,
  EdicionTutor, EstadoDeCuenta, Grupo, NivelEscolar, NuevoGrupo, NuevoPago, PagoEscolar, ReglasCobranza,
  ResultadoImportacion,
} from './escolar.model';

/** Control escolar en el panel. El token lo agrega el interceptor del panel. */
@Injectable({ providedIn: 'root' })
export class EscolarApi {
  private readonly http = inject(HttpClient);

  private url(slug: string, resto = ''): string {
    return `${environment.apiUrl}/admin/negocios/${encodeURIComponent(slug)}/escolar${resto}`;
  }

  // ---------------------------------------------------------------- Escuela

  niveles(slug: string): Observable<NivelEscolar[]> {
    return this.http.get<NivelEscolar[]>(this.url(slug, '/niveles'));
  }

  guardarNivel(slug: string, nivel: string, datos: { activo: boolean; rvoe: string | null; cct: string | null }): Observable<NivelEscolar> {
    return this.http.put<NivelEscolar>(this.url(slug, `/niveles/${nivel}`), datos);
  }

  ciclos(slug: string): Observable<Ciclo[]> {
    return this.http.get<Ciclo[]>(this.url(slug, '/ciclos'));
  }

  crearCiclo(slug: string, datos: EdicionCiclo): Observable<Ciclo> {
    return this.http.post<Ciclo>(this.url(slug, '/ciclos'), datos);
  }

  editarCiclo(slug: string, id: number, datos: EdicionCiclo): Observable<Ciclo> {
    return this.http.put<Ciclo>(this.url(slug, `/ciclos/${id}`), datos);
  }

  /** Sin ciclo: los del ciclo actual. */
  grupos(slug: string, ciclo?: number | null): Observable<Grupo[]> {
    return this.http.get<Grupo[]>(this.url(slug, '/grupos'), { params: ciclo ? { ciclo } : {} });
  }

  crearGrupo(slug: string, datos: NuevoGrupo): Observable<Grupo> {
    return this.http.post<Grupo>(this.url(slug, '/grupos'), datos);
  }

  editarGrupo(slug: string, id: number, datos: { nombre: string; cupo: number | null; activo: boolean }): Observable<Grupo> {
    return this.http.put<Grupo>(this.url(slug, `/grupos/${id}`), datos);
  }

  // ---------------------------------------------------------------- Alumnos

  alumnos(slug: string, filtro: { q?: string; grupo?: number | null }): Observable<AlumnoResumen[]> {
    const params: Record<string, string> = {};
    if (filtro.q?.trim()) params['q'] = filtro.q.trim();
    if (filtro.grupo) params['grupo'] = String(filtro.grupo);
    return this.http.get<AlumnoResumen[]>(this.url(slug, '/alumnos'), { params });
  }

  alumno(slug: string, id: number): Observable<AlumnoDetalle> {
    return this.http.get<AlumnoDetalle>(this.url(slug, `/alumnos/${id}`));
  }

  crearAlumno(slug: string, datos: EdicionAlumno): Observable<AlumnoDetalle> {
    return this.http.post<AlumnoDetalle>(this.url(slug, '/alumnos'), datos);
  }

  editarAlumno(slug: string, id: number, datos: EdicionAlumno): Observable<AlumnoDetalle> {
    return this.http.put<AlumnoDetalle>(this.url(slug, `/alumnos/${id}`), datos);
  }

  agregarTutor(slug: string, id: number, datos: EdicionTutor): Observable<AlumnoDetalle> {
    return this.http.post<AlumnoDetalle>(this.url(slug, `/alumnos/${id}/tutores`), datos);
  }

  quitarTutor(slug: string, id: number, tutor: number): Observable<AlumnoDetalle> {
    return this.http.delete<AlumnoDetalle>(this.url(slug, `/alumnos/${id}/tutores/${tutor}`));
  }

  inscribir(slug: string, id: number, grupoId: number): Observable<AlumnoDetalle> {
    return this.http.post<AlumnoDetalle>(this.url(slug, `/alumnos/${id}/inscripcion`), { grupoId });
  }

  baja(slug: string, id: number): Observable<AlumnoDetalle> {
    return this.http.post<AlumnoDetalle>(this.url(slug, `/alumnos/${id}/baja`), {});
  }

  reactivar(slug: string, id: number): Observable<AlumnoDetalle> {
    return this.http.post<AlumnoDetalle>(this.url(slug, `/alumnos/${id}/reactivar`), {});
  }

  /** Sin confirmar = vista previa (no guarda nada). */
  importar(slug: string, csv: string, confirmar: boolean): Observable<ResultadoImportacion> {
    return this.http.post<ResultadoImportacion>(this.url(slug, '/alumnos/importar'), csv, {
      params: confirmar ? { confirmar: 'true' } : {},
      headers: new HttpHeaders({ 'Content-Type': 'text/csv; charset=UTF-8' }),
    });
  }

  // ---------------------------------------------------------------- Cobranza

  reglas(slug: string): Observable<ReglasCobranza> {
    return this.http.get<ReglasCobranza>(this.url(slug, '/cobranza/reglas'));
  }

  guardarReglas(slug: string, datos: ReglasCobranza): Observable<ReglasCobranza> {
    return this.http.put<ReglasCobranza>(this.url(slug, '/cobranza/reglas'), datos);
  }

  conceptos(slug: string): Observable<Concepto[]> {
    return this.http.get<Concepto[]>(this.url(slug, '/cobranza/conceptos'));
  }

  crearConcepto(slug: string, datos: EdicionConcepto): Observable<Concepto> {
    return this.http.post<Concepto>(this.url(slug, '/cobranza/conceptos'), datos);
  }

  editarConcepto(slug: string, id: number, datos: EdicionConcepto): Observable<Concepto> {
    return this.http.put<Concepto>(this.url(slug, `/cobranza/conceptos/${id}`), datos);
  }

  generarCargos(slug: string, conceptoId: number, periodo: string): Observable<{ generados: number; yaExistian: number; total: number }> {
    return this.http.post<{ generados: number; yaExistian: number; total: number }>(
      this.url(slug, '/cobranza/cargos/generar'), { conceptoId, periodo });
  }

  guardarBeca(slug: string, alumno: number, porcentaje: number, motivo: string | null): Observable<Beca> {
    return this.http.put<Beca>(this.url(slug, `/cobranza/alumnos/${alumno}/beca`), { porcentaje, motivo });
  }

  estadoDeCuenta(slug: string, alumno: number): Observable<EstadoDeCuenta> {
    return this.http.get<EstadoDeCuenta>(this.url(slug, `/cobranza/alumnos/${alumno}`));
  }

  cargar(slug: string, alumno: number, conceptoId: number, monto: number | null, descripcion: string | null): Observable<EstadoDeCuenta> {
    return this.http.post<EstadoDeCuenta>(this.url(slug, `/cobranza/alumnos/${alumno}/cargos`), { conceptoId, monto, descripcion });
  }

  cancelarCargo(slug: string, alumno: number, cargo: number): Observable<EstadoDeCuenta> {
    return this.http.post<EstadoDeCuenta>(this.url(slug, `/cobranza/alumnos/${alumno}/cargos/${cargo}/cancelar`), {});
  }

  pagar(slug: string, alumno: number, datos: NuevoPago): Observable<PagoEscolar> {
    return this.http.post<PagoEscolar>(this.url(slug, `/cobranza/alumnos/${alumno}/pagos`), datos);
  }

  cancelarPago(slug: string, pago: number, motivo: string): Observable<PagoEscolar> {
    return this.http.post<PagoEscolar>(this.url(slug, `/cobranza/pagos/${pago}/cancelar`), { motivo });
  }

  adeudos(slug: string): Observable<Adeudo[]> {
    return this.http.get<Adeudo[]>(this.url(slug, '/cobranza/adeudos'));
  }
}
