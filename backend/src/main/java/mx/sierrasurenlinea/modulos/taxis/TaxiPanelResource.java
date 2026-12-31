package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.narayana.jta.QuarkusTransaction;
import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.AsignacionHoy;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.CambioDeLugar;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.ChoferDto;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.ChoferNuevo;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.EdicionChofer;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.EdicionFoto;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.EdicionMapaPasajero;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.EdicionRol;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.EdicionTurno;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.EdicionUnidad;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.FilaLista;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.MovimientoNuevo;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.Reserva;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.Resumen;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.SolicitudFoto;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.TaxiMapa;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.UnidadDto;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.UnidadHoy;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.ViajesSitio;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.fotos.Avatares;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.time.Instant;
import java.util.List;

/**
 * Panel de un sitio de taxis: turno, unidades, choferes y «chofer del día» (quién maneja cada unidad hoy).
 * Lo usan el administrador, el presidente del sitio (su encargado) y la base. Aquí solo se valida el
 * acceso y se traduce HTTP; la lógica vive en {@link Flota}, {@link TurnoDelDia} y {@link Viajes}.
 */
@Path("/api/admin/negocios/{slug}/taxis")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({Rol.DUENO, Rol.ENCARGADO, Rol.BASE})
public class TaxiPanelResource {

    @Inject
    SesionActual sesion;

    @Inject
    Flota flota;

    @Inject
    TurnoDelDia turno;

    @Inject
    Viajes viajes;

    @Inject
    RolDeTurnos rol;

    /** El sitio, si existe, es de taxis y quien entra es el administrador, su presidente o su base. */
    Negocio sitio(String slug) {
        Negocio n = Negocio.porSlug(slug).orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe el sitio " + slug + "."));
        if (!n.tieneModulo(Modulo.TAXIS)) {
            throw Errores.de(Status.NOT_FOUND, n.nombre + " no es un sitio de taxis.");
        }
        Usuario u = sesion.usuario();
        boolean suyo = u.negocio != null && u.negocio.id.equals(n.id);
        if (!u.esDueno() && !(suyo && (Rol.ENCARGADO.equals(u.rol) || Rol.BASE.equals(u.rol)))) {
            throw Errores.de(Status.FORBIDDEN, "Solo puedes ver tu sitio.");
        }
        return n;
    }

    // ------------------------------------------------------------------ Resumen y turno

    @GET
    @Transactional
    public Resumen resumen(@PathParam("slug") String slug) {
        return turno.resumen(sitio(slug), sesion.usuario());
    }

    /** El turno lo cambian el administrador y el presidente; la base no. */
    @PUT
    @Path("/turno")
    @Transactional
    public Resumen turno(@PathParam("slug") String slug, @Valid @NotNull EdicionTurno e) {
        return turno.cambiarTurno(sitio(slug), e, sesion.usuario());
    }

    /** Si los taxis libres aparecen en el mapa del pasajero. Solo el administrador de la plataforma. */
    @PUT
    @Path("/mapa-pasajero")
    @Transactional
    public Resumen mapaPasajero(@PathParam("slug") String slug, @NotNull EdicionMapaPasajero e) {
        return turno.mapaPasajero(sitio(slug), e.activo(), sesion.usuario());
    }

    /** Si se puede pedir taxi sin cuenta. No lo cambia la base. */
    @PUT
    @Path("/invitados")
    @Transactional
    public Resumen invitados(@PathParam("slug") String slug, @NotNull TaxiDtos.EdicionInvitados e) {
        return turno.invitados(sitio(slug), e.activo(), sesion.usuario());
    }

    /** Recargo nocturno: cuánto y en qué horario. No lo cambia la base. */
    @PUT
    @Path("/nocturno")
    @Transactional
    public Resumen nocturno(@PathParam("slug") String slug, @Valid @NotNull TaxiDtos.EdicionNocturno e) {
        return turno.cambiarNocturno(sitio(slug), e, sesion.usuario());
    }

    /** Rol de turnos: activarlo o apagarlo y el tiempo para contestar. No lo cambia la base. */
    @PUT
    @Path("/rol")
    @Transactional
    public Resumen rol(@PathParam("slug") String slug, @NotNull EdicionRol e) {
        Negocio n = sitio(slug);
        rol.configurar(n, e.activo(), e.segundos(), sesion.usuario());
        return turno.resumen(n, sesion.usuario());
    }

    /** La base cambia el lugar de un chofer en el rol (1 = el primero). */
    @PUT
    @Path("/rol/{choferId}")
    @Transactional
    public ViajesSitio moverEnRol(@PathParam("slug") String slug, @PathParam("choferId") Long choferId,
                                  @NotNull CambioDeLugar c) {
        Negocio n = sitio(slug);
        rol.mover(n, choferId, c.lugar(), sesion.usuario());
        return Viajes.deSitio(n);
    }

    // ------------------------------------------------------------------ Unidades

    @GET
    @Path("/unidades")
    @Transactional
    public List<UnidadDto> unidades(@PathParam("slug") String slug) {
        return flota.unidades(sitio(slug));
    }

    @POST
    @Path("/unidades")
    @Transactional
    public Response crearUnidad(@PathParam("slug") String slug, @Valid @NotNull EdicionUnidad e) {
        UnidadDto u = flota.crearUnidad(sitio(slug), e, sesion.usuario());
        return Response.status(Status.CREATED).entity(u).build();
    }

    @PUT
    @Path("/unidades/{id}")
    @Transactional
    public UnidadDto editarUnidad(@PathParam("slug") String slug, @PathParam("id") Long id,
                                  @Valid @NotNull EdicionUnidad e) {
        return flota.editarUnidad(sitio(slug), id, e, sesion.usuario());
    }

    // ------------------------------------------------------------------ Choferes

    @GET
    @Path("/choferes")
    @Transactional
    public List<ChoferDto> choferes(@PathParam("slug") String slug) {
        return flota.choferes(sitio(slug));
    }

    /** Alta de chofer: crea su cuenta (entra con su teléfono) y su ficha. */
    @POST
    @Path("/choferes")
    @Transactional
    public Response crearChofer(@PathParam("slug") String slug, @Valid @NotNull EdicionChofer e) {
        ChoferNuevo nuevo = flota.crearChofer(sitio(slug), e, sesion.usuario());
        return Response.status(Status.CREATED).entity(nuevo).build();
    }

    @PUT
    @Path("/choferes/{id}")
    @Transactional
    public ChoferDto editarChofer(@PathParam("slug") String slug, @PathParam("id") Long id,
                                  @Valid @NotNull EdicionChofer e) {
        return flota.editarChofer(sitio(slug), id, e, sesion.usuario());
    }

    /** Contraseña nueva para el chofer (la olvidó): solo se ve en esta respuesta. */
    @POST
    @Path("/choferes/{id}/contrasena")
    @Transactional
    public ChoferNuevo contrasena(@PathParam("slug") String slug, @PathParam("id") Long id) {
        return flota.nuevaContrasena(sitio(slug), id, sesion.usuario());
    }

    /** Permiso para subir la foto del chofer (la que verá el pasajero); luego se guarda con PUT. */
    @POST
    @Path("/choferes/{id}/foto")
    @Transactional
    public Avatares.PermisoFoto pedirFoto(@PathParam("slug") String slug, @PathParam("id") Long id,
                                          @NotNull SolicitudFoto s) {
        return flota.pedirFoto(sitio(slug), id, s.tipo(), s.bytes());
    }

    @PUT
    @Path("/choferes/{id}/foto")
    @Transactional
    public ChoferDto guardarFoto(@PathParam("slug") String slug, @PathParam("id") Long id, @NotNull EdicionFoto e) {
        return flota.guardarFoto(sitio(slug), id, e.avatar(), sesion.usuario());
    }

    // ------------------------------------------------------------------ Chofer del día y pase de lista

    @GET
    @Path("/hoy")
    @Transactional
    public List<UnidadHoy> hoy(@PathParam("slug") String slug) {
        return turno.unidadesHoy(sitio(slug));
    }

    /** Asigna (o quita, con choferId vacío) quién maneja la unidad hoy. */
    @PUT
    @Path("/hoy/{unidadId}")
    @Transactional
    public List<UnidadHoy> asignar(@PathParam("slug") String slug, @PathParam("unidadId") Long unidadId,
                                   @NotNull AsignacionHoy a) {
        return turno.asignar(sitio(slug), unidadId, a.choferId(), sesion.usuario());
    }

    /** Pase de lista de hoy (ver {@link TurnoDelDia#lista}). */
    @GET
    @Path("/lista")
    @Transactional
    public List<FilaLista> lista(@PathParam("slug") String slug) {
        return turno.lista(sitio(slug));
    }

    /** La base registra un movimiento del chofer (ver {@link TurnoDelDia#marcar}). */
    @POST
    @Path("/lista/{choferId}")
    @Transactional
    public List<FilaLista> marcar(@PathParam("slug") String slug, @PathParam("choferId") Long choferId,
                                  @Valid @NotNull MovimientoNuevo m) {
        return turno.marcar(sitio(slug), choferId, m.tipo(), m.motivo(), sesion.usuario());
    }

    @GET
    @Path("/mapa")
    @Transactional
    public List<TaxiMapa> mapa(@PathParam("slug") String slug) {
        return turno.mapa(sitio(slug));
    }

    // ------------------------------------------------------------------ Calificaciones y quejas (presidente)

    @Inject
    Opiniones opiniones;

    @GET
    @Path("/calificaciones")
    @Transactional
    public Opiniones.Resumen calificaciones(@PathParam("slug") String slug) {
        return opiniones.resumen(sitio(slug), sesion.usuario());
    }

    @GET
    @Path("/quejas")
    @Transactional
    public List<Opiniones.QuejaDto> quejas(@PathParam("slug") String slug) {
        return opiniones.delSitio(sitio(slug), sesion.usuario());
    }

    @PUT
    @Path("/quejas/{id}")
    @Transactional
    public List<Opiniones.QuejaDto> responderQueja(@PathParam("slug") String slug, @PathParam("id") Long id,
                                                   @Valid @NotNull Opiniones.RespuestaQueja r) {
        return opiniones.responder(sitio(slug), id, r, sesion.usuario());
    }

    // ------------------------------------------------------------------ Tablero (presidente)

    @Inject
    TableroSitio tablero;

    /** Cómo va el sitio hoy, en 7 o en 30 días. Lo ven el presidente y el administrador. */
    @GET
    @Path("/tablero")
    @Transactional
    public TableroSitio.Tablero tablero(@PathParam("slug") String slug, @jakarta.ws.rs.QueryParam("dias") Integer dias,
                                        @jakarta.ws.rs.QueryParam("pruebas") boolean pruebas) {
        return tablero.de(sitio(slug), dias == null ? 1 : dias, pruebas, sesion.usuario());
    }

    // ------------------------------------------------------------------ Viajes

    @GET
    @Path("/viajes")
    public ViajesSitio viajes(@PathParam("slug") String slug) {
        Long id = sesion.alEntrar(() -> sitio(slug).id);
        rol.alDia(id, Instant.now());
        return QuarkusTransaction.requiringNew().call(() -> {
            viajes.procesarProgramados(Instant.now());
            return Viajes.deSitio(sitio(slug));
        });
    }

    /** La base asigna (o reasigna) el viaje a un chofer en servicio. */
    @PUT
    @Path("/viajes/{id}/chofer")
    @Transactional
    public ViajesSitio asignarViaje(@PathParam("slug") String slug, @PathParam("id") Long id, @NotNull AsignacionHoy a) {
        Negocio n = sitio(slug);
        Viaje v = Viajes.delSitio(n, id);
        if (a.choferId() == null) {
            throw Errores.de(Status.BAD_REQUEST, "Elige el chofer.");
        }
        viajes.asignar(v, flota.chofer(n, a.choferId()), sesion.usuario());
        return Viajes.deSitio(n);
    }

    /** Reserva (o quita, con choferId null) el chofer de un viaje programado. */
    @PUT
    @Path("/viajes/{id}/reserva")
    @Transactional
    public ViajesSitio reservar(@PathParam("slug") String slug, @PathParam("id") Long id, @NotNull Reserva r) {
        Negocio n = sitio(slug);
        viajes.reservar(Viajes.delSitio(n, id), r.choferId() == null ? null : flota.chofer(n, r.choferId()),
                sesion.usuario());
        return Viajes.deSitio(n);
    }

    @POST
    @Path("/viajes/{id}/cancelar")
    @Transactional
    public ViajesSitio cancelarViaje(@PathParam("slug") String slug, @PathParam("id") Long id, Viajes.Motivo m) {
        Negocio n = sitio(slug);
        viajes.cancelar(Viajes.delSitio(n, id), MensajeViaje.BASE, m == null ? null : m.motivo(), sesion.usuario(), null);
        return Viajes.deSitio(n);
    }

    @Inject
    RutaDelViaje rutas;

    @Inject
    Sos sos;

    /** La base o el presidente dan por atendida una alerta SOS, con lo que se hizo. Devuelve las que siguen activas. */
    @PUT
    @Path("/sos/{id}")
    @Transactional
    public List<Sos.Alerta> atenderSos(@PathParam("slug") String slug, @PathParam("id") Long id, @Valid @NotNull Sos.Cierre c) {
        return sos.atender(sitio(slug), id, c.nota(), sesion.usuario());
    }

    @PUT
    @Path("/ruta-base")
    @Transactional
    public Resumen rutaBase(@PathParam("slug") String slug, @NotNull TaxiDtos.EdicionRutaBase e) {
        return turno.rutaBase(sitio(slug), e.activo(), sesion.usuario());
    }

    /**
     * El recorrido del viaje (camino a recoger y trayecto a bordo), para revisarlo en el mapa. Lo ven el
     * administrador y el presidente; la base, solo si el presidente se lo activó.
     */
    @GET
    @Path("/viajes/{id}/ruta")
    @Transactional
    public RutaDelViaje.Ruta ruta(@PathParam("slug") String slug, @PathParam("id") Long id) {
        Negocio n = sitio(slug);
        Viaje v = Viaje.findById(id);
        if (v == null || !v.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese viaje.");
        }
        // Con un SOS, la base ve la ruta de ese viaje aunque no tenga el permiso.
        if (!TaxiSitio.de(n).veRuta(sesion.usuario()) && !Sos.huboEn(v)) {
            throw Errores.de(Status.FORBIDDEN, "La ruta de los viajes la ve el presidente del sitio.");
        }
        return rutas.de(v);
    }

    @POST
    @Path("/viajes/{id}/mensajes")
    @Transactional
    public ViajesSitio mensajeViaje(@PathParam("slug") String slug, @PathParam("id") Long id,
                                    @Valid @NotNull Viajes.Texto t) {
        Negocio n = sitio(slug);
        viajes.mensaje(Viajes.delSitio(n, id), MensajeViaje.BASE, t.texto());
        return Viajes.deSitio(n);
    }
}
