import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  Adeudo, AlumnoDetalle, AlumnoResumen, Beca, Ciclo, Concepto, EdicionAlumno, EdicionCiclo, EdicionConcepto,
  EdicionTutor, EstadoDeCuenta, Grupo, NivelEscolar, NuevoGrupo, NuevoPago, PagoEnLinea, PagoEscolar, Recibo, ReglasCobranza,
  ResultadoImportacion, ResumenDeEscuela,
} from './escolar.model';
import {
  Boleta, CapturaCalificaciones, EdicionMateria, EdicionPeriodo, EstadoAsistencia, Falta, Materia, PaseDeLista, Periodo,
} from './academico.model';
import { GrupoACargo, PersonaEscolar, RolEscolar } from './personal.model';
import { Circular, DetalleCircular, InvitacionPortal, NuevaCircular } from './portal.model';

/** Control escolar en el panel. El token lo agrega el interceptor del panel. */
@Injectable({ providedIn: 'root' })
export class EscolarApi {
  private readonly http = inject(HttpClient);

  private url(slug: string, resto = ''): string {
    return `${environment.apiUrl}/admin/negocios/${encodeURIComponent(slug)}/escolar${resto}`;
  }

  // ---------------------------------------------------------------- Escuela

  /** Los números para el resumen de la dirección. */
  resumen(slug: string): Observable<ResumenDeEscuela> {
    return this.http.get<ResumenDeEscuela>(this.url(slug, '/resumen'));
  }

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
  /** soloCorrectos = guarda los renglones buenos aunque otros tengan errores. */
  importar(slug: string, csv: string, confirmar: boolean, soloCorrectos = false): Observable<ResultadoImportacion> {
    return this.http.post<ResultadoImportacion>(this.url(slug, '/alumnos/importar'), csv, {
      params: { ...(confirmar ? { confirmar: 'true' } : {}), ...(soloCorrectos ? { soloCorrectos: 'true' } : {}) },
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

  recibo(slug: string, pago: number): Observable<Recibo> {
    return this.http.get<Recibo>(this.url(slug, `/cobranza/pagos/${pago}/recibo`));
  }

  pagosEnLinea(slug: string): Observable<PagoEnLinea[]> {
    return this.http.get<PagoEnLinea[]>(this.url(slug, '/cobranza/pagos-en-linea'));
  }

  adeudos(slug: string): Observable<Adeudo[]> {
    return this.http.get<Adeudo[]>(this.url(slug, '/cobranza/adeudos'));
  }

  // ---------------------------------------------------------------- Académico

  materias(slug: string, filtro: { nivel?: string; grado?: number } = {}): Observable<Materia[]> {
    const params: Record<string, string> = {};
    if (filtro.nivel) params['nivel'] = filtro.nivel;
    if (filtro.grado) params['grado'] = String(filtro.grado);
    return this.http.get<Materia[]>(this.url(slug, '/academico/materias'), { params });
  }

  crearMateria(slug: string, datos: EdicionMateria): Observable<Materia> {
    return this.http.post<Materia>(this.url(slug, '/academico/materias'), datos);
  }

  editarMateria(slug: string, id: number, datos: EdicionMateria): Observable<Materia> {
    return this.http.put<Materia>(this.url(slug, `/academico/materias/${id}`), datos);
  }

  /** Sin ciclo: los del ciclo actual. */
  periodos(slug: string, ciclo?: number | null): Observable<Periodo[]> {
    return this.http.get<Periodo[]>(this.url(slug, '/academico/periodos'), { params: ciclo ? { ciclo } : {} });
  }

  crearPeriodo(slug: string, datos: EdicionPeriodo): Observable<Periodo> {
    return this.http.post<Periodo>(this.url(slug, '/academico/periodos'), datos);
  }

  crearTrimestres(slug: string): Observable<Periodo[]> {
    return this.http.post<Periodo[]>(this.url(slug, '/academico/periodos/trimestres'), {});
  }

  editarPeriodo(slug: string, id: number, datos: EdicionPeriodo): Observable<Periodo> {
    return this.http.put<Periodo>(this.url(slug, `/academico/periodos/${id}`), datos);
  }

  captura(slug: string, grupo: number, materia: number, periodo: number): Observable<CapturaCalificaciones> {
    return this.http.get<CapturaCalificaciones>(this.url(slug, `/academico/grupos/${grupo}/calificaciones`), { params: { materia, periodo } });
  }

  guardarCalificaciones(slug: string, grupo: number, materiaId: number, periodoId: number,
                        calificaciones: { alumnoId: number; valor: number | null; observacion: string | null }[]): Observable<CapturaCalificaciones> {
    return this.http.put<CapturaCalificaciones>(this.url(slug, `/academico/grupos/${grupo}/calificaciones`),
      { materiaId, periodoId, calificaciones });
  }

  paseDeLista(slug: string, grupo: number, fecha: string): Observable<PaseDeLista> {
    return this.http.get<PaseDeLista>(this.url(slug, `/academico/grupos/${grupo}/asistencia`), { params: { fecha } });
  }

  guardarAsistencia(slug: string, grupo: number, fecha: string,
                    registros: { alumnoId: number; estado: EstadoAsistencia | null; nota: string | null }[]): Observable<PaseDeLista> {
    return this.http.put<PaseDeLista>(this.url(slug, `/academico/grupos/${grupo}/asistencia`), { fecha, registros });
  }

  faltas(slug: string, fecha: string): Observable<Falta[]> {
    return this.http.get<Falta[]>(this.url(slug, '/academico/faltas'), { params: { fecha } });
  }

  boleta(slug: string, alumno: number, ciclo?: number | null): Observable<Boleta> {
    return this.http.get<Boleta>(this.url(slug, `/academico/alumnos/${alumno}/boleta`), { params: ciclo ? { ciclo } : {} });
  }

  // ---------------------------------------------------------------- Personal

  /** Los grupos que puede atender quien entra (el maestro, solo los suyos), con sus materias. */
  misGrupos(slug: string): Observable<GrupoACargo[]> {
    return this.http.get<GrupoACargo[]>(this.url(slug, '/personal/mis-grupos'));
  }

  personal(slug: string): Observable<PersonaEscolar[]> {
    return this.http.get<PersonaEscolar[]>(this.url(slug, '/personal'));
  }

  crearPersona(slug: string, datos: { nombre: string; telefono: string; rol: RolEscolar; contrasena: string }): Observable<PersonaEscolar> {
    return this.http.post<PersonaEscolar>(this.url(slug, '/personal'), datos);
  }

  editarPersona(slug: string, id: number, datos: { nombre: string; telefono: string | null; activo: boolean }): Observable<PersonaEscolar> {
    return this.http.put<PersonaEscolar>(this.url(slug, `/personal/${id}`), datos);
  }

  cambiarContrasena(slug: string, id: number, nueva: string): Observable<void> {
    return this.http.put<void>(this.url(slug, `/personal/${id}/contrasena`), { nueva });
  }

  asignar(slug: string, id: number, grupoId: number, materiaId: number | null): Observable<PersonaEscolar> {
    return this.http.post<PersonaEscolar>(this.url(slug, `/personal/${id}/asignaciones`), { grupoId, materiaId });
  }

  quitarAsignacion(slug: string, id: number, asignacion: number): Observable<PersonaEscolar> {
    return this.http.delete<PersonaEscolar>(this.url(slug, `/personal/${id}/asignaciones/${asignacion}`));
  }

  // ---------------------------------------------------------------- Portal de padres y circulares

  invitarAlPortal(slug: string, tutor: number): Observable<InvitacionPortal> {
    return this.http.post<InvitacionPortal>(this.url(slug, `/tutores/${tutor}/invitacion`), {});
  }

  quitarAccesoAlPortal(slug: string, tutor: number): Observable<void> {
    return this.http.delete<void>(this.url(slug, `/tutores/${tutor}/acceso`));
  }

  circulares(slug: string): Observable<Circular[]> {
    return this.http.get<Circular[]>(this.url(slug, '/circulares'));
  }

  publicarCircular(slug: string, datos: NuevaCircular): Observable<Circular> {
    return this.http.post<Circular>(this.url(slug, '/circulares'), datos);
  }

  circular(slug: string, id: number): Observable<DetalleCircular> {
    return this.http.get<DetalleCircular>(this.url(slug, `/circulares/${id}`));
  }

  retirarCircular(slug: string, id: number): Observable<Circular> {
    return this.http.post<Circular>(this.url(slug, `/circulares/${id}/retirar`), {});
  }
}
