package mx.sierrasurenlinea.modulos.taxis;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.clientes.SesionCliente;
import mx.sierrasurenlinea.plataforma.comun.LimitePedidos;

/**
 * El pasajero (cliente con cuenta): pide un taxi a un sitio, sigue su viaje, le escribe al chofer
 * y puede cancelar antes de subir.
 */
@Path("/api/clientes/taxis")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed(SesionCliente.ROL)
public class ViajeClienteResource {

    @Inject
    SesionCliente sesion;

    @Inject
    Viajes viajes;

    @Inject
    LimitePedidos limite;

    @POST
    @Path("/sitios/{slug}/viajes")
    @Transactional
    public Response pedir(@PathParam("slug") String slug, @Valid @NotNull Viajes.Solicitud s) {
        Cliente c = sesion.cliente();
        if (!limite.permitir("taxi-cliente-" + c.id)) {
            throw Errores.de(429, "Pediste muchos viajes seguidos. Espera unos minutos o llama a la base.");
        }
        Negocio n = Negocio.visiblePorSlug(slug, c.probador)
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe ese sitio."));
        Viaje v = viajes.pedir(c, n, s);
        return Response.status(Status.CREATED).entity(Viajes.dto(v, true)).build();
    }

    /**
     * Cuántos taxis libres hay ahora y, si el pasajero dio su ubicación, a cuántos minutos está el
     * más cercano. No dice dónde están.
     */

    @GET
    @Path("/sitios/{slug}/espera")
    @Transactional
    public TaxiDtos.Espera espera(@PathParam("slug") String slug, @jakarta.ws.rs.QueryParam("lat") Double lat,
                         @jakarta.ws.rs.QueryParam("lng") Double lng) {
        Cliente c = sesion.cliente();
        Negocio n = Negocio.visiblePorSlug(slug, c.probador)
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe ese sitio."));
        return Viajes.espera(n, mx.sierrasurenlinea.plataforma.comun.Ubicacion.de(lat, lng));
    }

    /** Mi viaje en curso (o 204 si no tengo). */
    @GET
    @Path("/viajes/activo")
    @Transactional
    public Response activo() {
        viajes.procesarProgramados(java.time.Instant.now());
        return Viaje.<Viaje>find("pedido.cliente = ?1 and estado in ?2 order by creado desc", sesion.cliente(), Viaje.ACTIVOS)
                .firstResultOptional()
                .map(v -> Response.ok(Viajes.dto(v, true)).build())
                .orElseGet(() -> Response.noContent().build());
    }

    /** Mis viajes programados que todavía esperan su hora. */
    @GET
    @Path("/viajes/programados")
    @Transactional
    public java.util.List<Viajes.ViajeDto> programados() {
        return Viaje.<Viaje>list("pedido.cliente = ?1 and estado = ?2 order by programadoPara", sesion.cliente(), Viaje.PROGRAMADO)
                .stream().map(v -> Viajes.dto(v, true)).toList();
    }

    /** Mis viajes terminados y cancelados con ese sitio, por páginas. */
    @GET
    @Path("/sitios/{slug}/viajes")
    @Transactional
    public MisViajes.Pagina historial(@PathParam("slug") String slug,
                                      @jakarta.ws.rs.QueryParam("pagina") @jakarta.ws.rs.DefaultValue("0") int pagina) {
        Cliente c = sesion.cliente();
        Negocio n = Negocio.visiblePorSlug(slug, c.probador)
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe ese sitio."));
        return MisViajes.de(c, n.id, pagina);
    }

    @GET
    @Path("/viajes/{id}")
    @Transactional
    public Viajes.ViajeDto ver(@PathParam("id") Long id) {
        return Viajes.dto(mio(id, false), true);
    }

    @POST
    @Path("/viajes/{id}/cancelar")
    @Transactional
    public Viajes.ViajeDto cancelar(@PathParam("id") Long id, Viajes.Motivo m) {
        Viaje v = mio(id, true);
        viajes.cancelar(v, MensajeViaje.PASAJERO, m == null ? null : m.motivo(), null, sesion.cliente());
        return Viajes.dto(v, true);
    }

    @Inject
    Sos sos;

    /** SOS del pasajero: avisa a la base y al presidente del sitio; el chofer no se entera. */
    @POST
    @Path("/viajes/{id}/sos")
    @Transactional
    public Viajes.ViajeDto sos(@PathParam("id") Long id, Sos.Activacion a) {
        Viaje v = mio(id, true);
        sos.activar(v, MensajeViaje.PASAJERO, a, null, sesion.cliente());
        return Viajes.dto(v, true);
    }

    /** Fue un error o ya está bien. */
    @POST
    @Path("/viajes/{id}/sos/cancelar")
    @Transactional
    public Viajes.ViajeDto cancelarSos(@PathParam("id") Long id) {
        Viaje v = mio(id, true);
        sos.cancelar(v, MensajeViaje.PASAJERO, null, sesion.cliente());
        return Viajes.dto(v, true);
    }

    @POST
    @Path("/viajes/{id}/mensajes")
    @Transactional
    public Viajes.ViajeDto mensaje(@PathParam("id") Long id, @Valid @NotNull Viajes.Texto t) {
        Viaje v = mio(id, false);
        viajes.mensaje(v, MensajeViaje.PASAJERO, t.texto());
        return Viajes.dto(v, true);
    }

    // ------------------------------------------------------------------ Calificar y quejarse

    @Inject
    Opiniones opiniones;

    @POST
    @Path("/viajes/{id}/calificacion")
    @Transactional
    public Viajes.ViajeDto calificar(@PathParam("id") Long id, @Valid @NotNull Opiniones.NuevaCalificacion c) {
        Viaje v = mio(id, true);
        opiniones.calificar(v, c);
        return Viajes.dto(v, true);
    }

    /** El último viaje que terminé y no he calificado (o 204). */
    @GET
    @Path("/viajes/por-calificar")
    @Transactional
    public Response porCalificar() {
        return Opiniones.porCalificar(sesion.cliente()).map(v -> Response.ok(Viajes.dto(v, true)).build())
                .orElseGet(() -> Response.noContent().build());
    }

    @GET
    @Path("/quejas")
    @Transactional
    public java.util.List<Opiniones.QuejaDto> quejas() {
        return Opiniones.mias(sesion.cliente());
    }

    @POST
    @Path("/sitios/{slug}/quejas")
    @Transactional
    public Response quejarse(@PathParam("slug") String slug, @Valid @NotNull Opiniones.NuevaQueja q) {
        Cliente c = sesion.cliente();
        Negocio n = Negocio.visiblePorSlug(slug, c.probador)
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe ese sitio."));
        Viaje v = q.viajeId() == null ? null : mio(q.viajeId(), false);
        return Response.status(Status.CREATED).entity(opiniones.levantar(c, n, q, v)).build();
    }

    @Inject
    Invitados invitados;

    /** El viaje que pedí sin cuenta (con este mismo celular) pasa a mi cuenta. */
    @POST
    @Path("/invitado/sumar")
    @Transactional
    public Viajes.ViajeDto sumarInvitado(@jakarta.ws.rs.HeaderParam(InvitadoResource.CLAVE) String clave) {
        return Viajes.dto(invitados.sumarACuenta(sesion.cliente(), clave), true);
    }

    private Viaje mio(Long id, boolean bloquear) {
        Viaje v = bloquear ? Viajes.paraCambiar(id) : Viaje.findById(id);
        Cliente c = sesion.cliente();
        if (v == null || v.pedido.cliente == null || !v.pedido.cliente.id.equals(c.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese viaje.");
        }
        return v;
    }

    /**
     * Taxis libres en el mapa, en ubicación aproximada, de los sitios donde el administrador lo activó.
     * {@code sitio} filtra a uno; sin él salen todos.
     */
    @GET
    @Path("/disponibles")
    @Transactional
    public Viajes.Disponibles disponibles(@jakarta.ws.rs.QueryParam("sitio") String sitio) {
        return Viajes.disponibles(sesion.cliente().probador, sitio);
    }
}
