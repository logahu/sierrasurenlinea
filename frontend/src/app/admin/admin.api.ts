import { CatalogoGiros, DatosGiro, GiroAdmin } from './sitio/giros';
import { DatosTemporada, ModoTema, PanelTema, TemporadaAdmin } from './sitio/tema';
import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, retry, throwError, timer } from 'rxjs';
import { environment } from '../../environments/environment';
import { Platillo, Restaurante, TipoEncargo } from '../catalogo/catalogo.model';
import {
  AnuncioAdmin, AnuncioEdicion, AgendaPanel, BloqueoAgenda, CitaAgenda, NuevoBloqueo, ResultadoBloqueo, CategoriaAdmin, CategoriaEdicion, ClienteAdmin, ColoniaAdmin, ConfiguracionAgenda, CuentaDePrueba, DatosColonia,
  ConfiguracionCobros, ConfiguracionRecepcionista, EdicionCobros, NuevoCobro, PagoAdmin,
  AltaNegocio, EquipoNegocio, FotosNegocio, Modulo, PaginaClientes, PaginaHistorial, Tablero, NegocioAdmin, NegocioEdicion, ProductoAdmin, ProductoEdicion, Usuario, RetoqueServicio, FormaAtencion } from './admin.model';

/** Endpoints del panel (/api/admin/...). El token lo agrega autorizacionInterceptor. */
@Injectable({ providedIn: 'root' })
export class AdminApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/admin`;

  // ---- Publicidad (solo el dueño)
  anuncios(): Observable<AnuncioAdmin[]> {
    return this.http.get<AnuncioAdmin[]>(`${this.base}/anuncios`);
  }

  crearAnuncio(datos: AnuncioEdicion): Observable<AnuncioAdmin> {
    return this.http.post<AnuncioAdmin>(`${this.base}/anuncios`, datos);
  }

  guardarAnuncio(id: number, datos: AnuncioEdicion): Observable<AnuncioAdmin> {
    return this.http.put<AnuncioAdmin>(`${this.base}/anuncios/${id}`, datos);
  }

  activarAnuncio(id: number, activo: boolean): Observable<AnuncioAdmin> {
    return this.http.put<AnuncioAdmin>(`${this.base}/anuncios/${id}/activo`, { activo });
  }

  negocios(): Observable<NegocioAdmin[]> {
    return this.http.get<NegocioAdmin[]>(`${this.base}/negocios`);
  }

  negocio(slug: string): Observable<NegocioAdmin> {
    return this.http.get<NegocioAdmin>(`${this.base}/negocios/${encodeURIComponent(slug)}`);
  }

  /** Alta de un negocio (solo el administrador). */
  crearNegocio(datos: AltaNegocio): Observable<NegocioAdmin> {
    return this.http.post<NegocioAdmin>(`${this.base}/negocios`, datos);
  }

  /** Prende o apaga un módulo del negocio (solo el administrador). */
  cambiarForma(slug: string, forma: FormaAtencion): Observable<NegocioAdmin> {
    return this.http.put<NegocioAdmin>(`${this.base}/negocios/${slug}/forma`, { forma });
  }

  cambiarModulo(slug: string, modulo: Modulo, activo: boolean): Observable<NegocioAdmin> {
    return this.http.put<NegocioAdmin>(`${this.base}/negocios/${encodeURIComponent(slug)}/modulos/${modulo}`, { activo });
  }

  guardarNegocio(slug: string, datos: NegocioEdicion): Observable<NegocioAdmin> {
    return this.http.put<NegocioAdmin>(`${this.base}/negocios/${encodeURIComponent(slug)}`, datos);
  }

  /** Fotos del carrusel de la página del negocio, en orden; vacía lo quita. */
  guardarGaleria(slug: string, fotos: string[]): Observable<NegocioAdmin> {
    return this.http.put<NegocioAdmin>(`${this.base}/negocios/${encodeURIComponent(slug)}/galeria`, { fotos });
  }

  cambiarEstado(slug: string, estado: 'PUBLICO' | 'PRUEBAS' | 'OCULTO'): Observable<NegocioAdmin> {
    return this.http.put<NegocioAdmin>(`${this.base}/negocios/${encodeURIComponent(slug)}/estado`, { estado });
  }

  cambiarProbador(id: number, probador: boolean): Observable<ClienteAdmin> {
    return this.http.put<ClienteAdmin>(`${this.base}/clientes/${id}/probador`, { probador });
  }

  cambiarVisible(slug: string, visible: boolean): Observable<NegocioAdmin> {
    return this.http.put<NegocioAdmin>(`${this.base}/negocios/${encodeURIComponent(slug)}/visible`, { visible });
  }

  cambiarVisibleApp(slug: string, visible: boolean): Observable<NegocioAdmin> {
    return this.http.put<NegocioAdmin>(`${this.base}/negocios/${encodeURIComponent(slug)}/visible-app`, { visible });
  }

  tablero(dias: number, negocio = ''): Observable<Tablero> {
    const params: Record<string, string> = { dias: String(dias) };
    if (negocio) params['negocio'] = negocio;
    return this.http.get<Tablero>(`${this.base}/tablero`, { params });
  }

  historial(filtro: { entidad?: string; negocio?: string; q?: string; pagina?: number }): Observable<PaginaHistorial> {
    const params: Record<string, string> = {};
    for (const [k, v] of Object.entries(filtro)) if (v !== undefined && v !== '') params[k] = String(v);
    return this.http.get<PaginaHistorial>(`${this.base}/historial`, { params });
  }

  fotos(slug: string): Observable<FotosNegocio> {
    return this.http.get<FotosNegocio>(`${this.base}/negocios/${encodeURIComponent(slug)}/fotos`);
  }

  borrarFoto(slug: string, id: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/negocios/${encodeURIComponent(slug)}/fotos/${id}`);
  }

  crearUsuariosDePrueba(): Observable<CuentaDePrueba[]> {
    return this.http.post<CuentaDePrueba[]>(`${this.base}/pruebas/usuarios`, {});
  }

  /** Equipo de prueba de un negocio: encargado, 2 repartidores, 2 empleados y 2 clientes probadores. */
  crearEquipoDePrueba(slug: string): Observable<CuentaDePrueba[]> {
    return this.http.post<CuentaDePrueba[]>(`${this.base}/pruebas/negocios/${encodeURIComponent(slug)}/usuarios`, {});
  }

  bajaUsuariosDePrueba(): Observable<{ usuarios: number; clientes: number }> {
    return this.http.post<{ usuarios: number; clientes: number }>(`${this.base}/pruebas/baja`, {});
  }

  clientes(f: { q?: string; grupo?: string; pedidos?: string; orden?: string; pagina?: number } = {}): Observable<PaginaClientes> {
    const params: Record<string, string> = {};
    for (const [k, v] of Object.entries(f)) if (v !== undefined && v !== '' && v !== null) params[k] = String(v);
    return this.http.get<PaginaClientes>(`${this.base}/clientes`, { params });
  }

  reiniciarContrasenaCliente(id: number, nueva: string): Observable<void> {
    return this.http.put<void>(`${this.base}/clientes/${id}/contrasena`, { nueva });
  }

  cambiarAccesoCliente(id: number, activo: boolean): Observable<ClienteAdmin> {
    return this.http.put<ClienteAdmin>(`${this.base}/clientes/${id}/activo`, { activo });
  }

  // ---------------------------------------------------------------- recepcionista de WhatsApp

  recepcionista(slug: string): Observable<ConfiguracionRecepcionista> {
    return this.http.get<ConfiguracionRecepcionista>(`${this.base}/negocios/${encodeURIComponent(slug)}/recepcionista`);
  }

  guardarRecepcionista(slug: string, c: Pick<ConfiguracionRecepcionista, 'trato' | 'reglas'>): Observable<ConfiguracionRecepcionista> {
    return this.http.put<ConfiguracionRecepcionista>(`${this.base}/negocios/${encodeURIComponent(slug)}/recepcionista`, c);
  }

  /** Conecta (o desconecta con null) el número y prende o apaga la recepcionista. Solo el administrador. */
  conectarWhatsApp(slug: string, phoneNumberId: string | null, botActivo: boolean): Observable<unknown> {
    return this.http.put(`${this.base}/negocios/${encodeURIComponent(slug)}/whatsapp`, { phoneNumberId, botActivo });
  }

  /** Pregunta a Meta si el servidor puede usar el número guardado. */
  probarNumeroWhatsApp(slug: string): Observable<{ telefono: string | null; nombre: string | null }> {
    return this.http.post<{ telefono: string | null; nombre: string | null }>(
      `${this.base}/negocios/${encodeURIComponent(slug)}/recepcionista/prueba-numero`, {});
  }

  // ---------------------------------------------------------------- equipo y agenda

  equipo(slug: string): Observable<EquipoNegocio> {
    return this.http.get<EquipoNegocio>(`${this.base}/negocios/${slug}/equipo`);
  }

  crearEmpleado(slug: string, d: { nombre: string; telefono: string; contrasena: string; especialidades: string }): Observable<Usuario> {
    return this.http.post<Usuario>(`${this.base}/negocios/${slug}/equipo`, d);
  }

  editarEmpleado(slug: string, id: number, d: { nombre: string; telefono?: string; especialidades?: string | null; activo?: boolean }): Observable<Usuario> {
    return this.http.put<Usuario>(`${this.base}/negocios/${slug}/equipo/${id}`, d);
  }

  contrasenaEmpleado(slug: string, id: number, nueva: string): Observable<void> {
    return this.http.put<void>(`${this.base}/negocios/${slug}/equipo/${id}/contrasena`, { nueva });
  }

  encargadoAtiende(slug: string, atiende: boolean): Observable<Usuario> {
    return this.http.put<Usuario>(`${this.base}/negocios/${slug}/equipo/encargado-atiende`, { atiende });
  }

  /** Citas desde una fecha (AAAA-MM-DD) durante varios días. El administrador indica el negocio. */
  agenda(desde: string, dias: number, negocio?: string): Observable<AgendaPanel> {
    const params: Record<string, string> = { desde, dias: String(dias) };
    if (negocio) params['negocio'] = negocio;
    return this.http.get<AgendaPanel>(`${this.base}/agenda`, { params });
  }

  configuracionAgenda(slug: string): Observable<ConfiguracionAgenda> {
    return this.http.get<ConfiguracionAgenda>(`${this.base}/agenda/negocios/${slug}/configuracion`);
  }

  guardarConfiguracionAgenda(slug: string, c: ConfiguracionAgenda): Observable<ConfiguracionAgenda> {
    return this.http.put<ConfiguracionAgenda>(`${this.base}/agenda/negocios/${slug}/configuracion`, c);
  }

  /** Servicios con sus días de aviso de retoque. */
  retoques(slug: string): Observable<RetoqueServicio[]> {
    return this.http.get<RetoqueServicio[]>(`${this.base}/agenda/negocios/${slug}/retoques`);
  }

  /** Fija (o quita, con null) cada cuántos días se invita a volver por ese servicio. */
  cambiarRetoque(slug: string, productoId: number, dias: number | null): Observable<RetoqueServicio> {
    return this.http.put<RetoqueServicio>(`${this.base}/agenda/negocios/${slug}/retoques/${productoId}`, { dias });
  }

  /** Días y horas sin servicio, de hoy en adelante. */
  bloqueosAgenda(slug: string): Observable<BloqueoAgenda[]> {
    return this.http.get<BloqueoAgenda[]>(`${this.base}/agenda/negocios/${slug}/bloqueos`);
  }

  bloquearAgenda(slug: string, b: NuevoBloqueo): Observable<ResultadoBloqueo> {
    return this.http.post<ResultadoBloqueo>(`${this.base}/agenda/negocios/${slug}/bloqueos`, b);
  }

  quitarBloqueoAgenda(slug: string, id: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/agenda/negocios/${slug}/bloqueos/${id}`);
  }

  /** Mueve una cita a otro día, hora o persona (solo el encargado). */
  reprogramarCita(pedidoId: number, c: { fecha: string; hora: string; empleadoId: number | null }): Observable<CitaAgenda> {
    return this.http.put<CitaAgenda>(`${this.base}/agenda/citas/${pedidoId}/horario`, c);
  }

  /** Tema del sitio: modo y calendario de temporadas (solo el dueño). */
  tema(): Observable<PanelTema> {
    return this.http.get<PanelTema>(`${this.base}/tema`);
  }

  cambiarModoTema(modo: ModoTema, tema: string | null): Observable<PanelTema> {
    return this.http.put<PanelTema>(`${this.base}/tema`, { modo, tema });
  }

  editarTemporada(slug: string, d: DatosTemporada): Observable<TemporadaAdmin> {
    return this.http.put<TemporadaAdmin>(`${this.base}/tema/temporadas/${slug}`, d);
  }

  giros(): Observable<CatalogoGiros> {
    return this.http.get<CatalogoGiros>(`${this.base}/giros`);
  }

  crearGiro(d: DatosGiro): Observable<GiroAdmin> {
    return this.http.post<GiroAdmin>(`${this.base}/giros`, d);
  }

  editarGiro(slug: string, d: DatosGiro): Observable<GiroAdmin> {
    return this.http.put<GiroAdmin>(`${this.base}/giros/${slug}`, d);
  }

  ordenarGiros(slugs: string[]): Observable<CatalogoGiros> {
    return this.http.put<CatalogoGiros>(`${this.base}/giros/orden`, { slugs });
  }

  eliminarGiro(slug: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/giros/${slug}`);
  }

  colonias(): Observable<{ colonias: ColoniaAdmin[]; zonas: string[] }> {
    // Reintenta mientras el servidor despierta (no reintenta si falta permiso).
    return this.http.get<{ colonias: ColoniaAdmin[]; zonas: string[] }>(`${this.base}/colonias`).pipe(
      retry({ count: 3, delay: (e: { status?: number }) => (e?.status === 401 || e?.status === 403 ? throwError(() => e) : timer(4000)) }),
    );
  }

  crearColonia(d: DatosColonia): Observable<ColoniaAdmin> {
    return this.http.post<ColoniaAdmin>(`${this.base}/colonias`, d);
  }

  editarColonia(id: number, d: DatosColonia): Observable<ColoniaAdmin> {
    return this.http.put<ColoniaAdmin>(`${this.base}/colonias/${id}`, d);
  }

  eliminarColonia(id: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/colonias/${id}`);
  }

  usuarios(): Observable<Usuario[]> {
    return this.http.get<Usuario[]>(`${this.base}/usuarios`);
  }

  crearEncargado(datos: {
    nombre: string;
    telefono: string;
    correo: string | null;
    contrasena: string;
    negocioSlug: string | null;
    rol?: string;
  }): Observable<Usuario> {
    return this.http.post<Usuario>(`${this.base}/usuarios`, datos);
  }

  editarUsuario(
    id: number,
    datos: { nombre: string; negocioSlug?: string | null; activo?: boolean; telefono?: string; correo?: string },
  ): Observable<Usuario> {
    return this.http.put<Usuario>(`${this.base}/usuarios/${id}`, datos);
  }

  reiniciarContrasena(id: number, nueva: string): Observable<void> {
    return this.http.put<void>(`${this.base}/usuarios/${id}/contrasena`, { nueva });
  }

  // ---- Catálogo de un negocio

  categorias(slug: string): Observable<CategoriaAdmin[]> {
    return this.http.get<CategoriaAdmin[]>(`${this.de(slug)}/categorias`);
  }

  crearCategoria(slug: string, datos: CategoriaEdicion): Observable<CategoriaAdmin> {
    return this.http.post<CategoriaAdmin>(`${this.de(slug)}/categorias`, datos);
  }

  editarCategoria(slug: string, id: number, datos: CategoriaEdicion): Observable<CategoriaAdmin> {
    return this.http.put<CategoriaAdmin>(`${this.de(slug)}/categorias/${id}`, datos);
  }

  /** Solo si ya no tiene productos; si los tiene, el servidor responde 409 con el motivo. */
  eliminarCategoria(slug: string, id: number): Observable<void> {
    return this.http.delete<void>(`${this.de(slug)}/categorias/${id}`);
  }

  productos(slug: string): Observable<ProductoAdmin[]> {
    return this.http.get<ProductoAdmin[]>(`${this.de(slug)}/productos`);
  }

  producto(slug: string, id: number): Observable<ProductoAdmin> {
    return this.http.get<ProductoAdmin>(`${this.de(slug)}/productos/${id}`);
  }

  crearProducto(slug: string, datos: ProductoEdicion): Observable<ProductoAdmin> {
    return this.http.post<ProductoAdmin>(`${this.de(slug)}/productos`, datos);
  }

  editarProducto(slug: string, id: number, datos: ProductoEdicion): Observable<ProductoAdmin> {
    return this.http.put<ProductoAdmin>(`${this.de(slug)}/productos/${id}`, datos);
  }

  /** Solo si nunca se pidió; si ya está en pedidos o citas, el servidor responde 409 (hay que ocultarlo). */
  eliminarProducto(slug: string, id: number): Observable<void> {
    return this.http.delete<void>(`${this.de(slug)}/productos/${id}`);
  }

  cambiarDisponible(slug: string, id: number, disponible: boolean): Observable<ProductoAdmin> {
    return this.http.put<ProductoAdmin>(`${this.de(slug)}/productos/${id}/disponible`, { disponible });
  }

  // ---- Lista del mandado (Encarguitos)

  tiposEncargo(slug: string): Observable<TipoEncargo[]> {
    return this.http.get<TipoEncargo[]>(`${this.de(slug)}/tipos-encargo`);
  }

  crearTipoEncargo(slug: string, datos: Omit<TipoEncargo, 'id'>): Observable<TipoEncargo> {
    return this.http.post<TipoEncargo>(`${this.de(slug)}/tipos-encargo`, datos);
  }

  editarTipoEncargo(slug: string, id: number | string, datos: Omit<TipoEncargo, 'id'>): Observable<TipoEncargo> {
    return this.http.put<TipoEncargo>(`${this.de(slug)}/tipos-encargo/${id}`, datos);
  }

  // ---- Comida a domicilio (Encarguitos)

  restaurantes(slug: string): Observable<Restaurante[]> {
    return this.http.get<Restaurante[]>(`${this.de(slug)}/restaurantes`);
  }

  guardarRestaurante(slug: string, r: Partial<Restaurante>): Observable<Restaurante> {
    const { id, platillos: _platillos, ...datos } = r;
    return id
      ? this.http.put<Restaurante>(`${this.de(slug)}/restaurantes/${id}`, datos)
      : this.http.post<Restaurante>(`${this.de(slug)}/restaurantes`, datos);
  }

  guardarPlatillo(slug: string, restauranteId: number, p: Partial<Platillo>): Observable<Platillo> {
    const { id, ...datos } = p;
    const base = `${this.de(slug)}/restaurantes/${restauranteId}/platillos`;
    return id ? this.http.put<Platillo>(`${base}/${id}`, datos) : this.http.post<Platillo>(base, datos);
  }

  private de(slug: string): string {
    return `${this.base}/negocios/${encodeURIComponent(slug)}`;
  }

  // ---- Cobros en línea
  configuracionCobros(slug: string): Observable<ConfiguracionCobros> {
    return this.http.get<ConfiguracionCobros>(`${this.base}/negocios/${encodeURIComponent(slug)}/cobros/configuracion`);
  }

  guardarCobros(slug: string, datos: EdicionCobros): Observable<ConfiguracionCobros> {
    return this.http.put<ConfiguracionCobros>(`${this.base}/negocios/${encodeURIComponent(slug)}/cobros/configuracion`, datos);
  }

  /** A dónde mandar al usuario para autorizar su cuenta de Mercado Pago. */
  conectarMercadoPago(slug: string): Observable<{ url: string }> {
    return this.http.post<{ url: string }>(`${this.base}/negocios/${encodeURIComponent(slug)}/cobros/conexion`, {});
  }

  desconectarMercadoPago(slug: string): Observable<ConfiguracionCobros> {
    return this.http.delete<ConfiguracionCobros>(`${this.base}/negocios/${encodeURIComponent(slug)}/cobros/conexion`);
  }

  pagos(slug: string, estado?: string): Observable<PagoAdmin[]> {
    const q = estado ? `?estado=${encodeURIComponent(estado)}` : '';
    return this.http.get<PagoAdmin[]>(`${this.base}/negocios/${encodeURIComponent(slug)}/cobros/pagos${q}`);
  }

  cobrar(slug: string, datos: NuevoCobro): Observable<PagoAdmin> {
    return this.http.post<PagoAdmin>(`${this.base}/negocios/${encodeURIComponent(slug)}/cobros/pagos`, datos);
  }

  cancelarCobro(slug: string, id: number): Observable<PagoAdmin> {
    return this.http.post<PagoAdmin>(`${this.base}/negocios/${encodeURIComponent(slug)}/cobros/pagos/${id}/cancelacion`, {});
  }

  reembolsar(slug: string, id: number): Observable<PagoAdmin> {
    return this.http.post<PagoAdmin>(`${this.base}/negocios/${encodeURIComponent(slug)}/cobros/pagos/${id}/reembolso`, {});
  }
}
