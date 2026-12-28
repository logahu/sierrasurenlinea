package mx.sierrasurenlinea.modulos.taxis;

import io.vertx.core.http.HttpServerRequest;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.comun.IpCliente;

/**
 * Pedir taxi sin cuenta y seguir ese viaje (ver {@link Invitados}). La clave del viaje va en la cabecera
 * {@code X-Viaje}, no en la dirección, para que no quede en los registros del servidor.
 */
@Path("/api/taxis/invitado")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@PermitAll
public class InvitadoResource {

    static final String CLAVE = "X-Viaje";

    @Inject
    Invitados invitados;

    @Inject
    Viajes viajes;

    @Context
    HttpServerRequest peticion;

    public record Activo(boolean activo) {
    }

    public record SolicitudInvitado(
            @NotBlank(message = "Escribe tu nombre.") @Size(max = 80, message = "Máximo 80 letras.") String nombre,
            @NotBlank(message = "Escribe tu celular.") @Size(max = 20) String telefono,
            @AssertTrue(message = "Para pedir debes aceptar el aviso de privacidad y los términos.") boolean acepta,
            @Valid @NotNull Viajes.Solicitud viaje) {
    }

    /** {@code clave}: solo se ve en esta respuesta; la guarda el navegador del pasajero. */
    public record ViajeDeInvitado(String clave, Viajes.ViajeDto viaje) {
    }

    @GET
    @Path("/sitios/{slug}")
    @Transactional
    public Activo activo(@PathParam("slug") String slug) {
        return new Activo(Invitados.activo(sitio(slug)));
    }

    @POST
    @Path("/sitios/{slug}/viajes")
    @Transactional
    public Response pedir(@PathParam("slug") String slug, @Valid @NotNull SolicitudInvitado s) {
        Invitados.Pedida p = invitados.pedir(sitio(slug), s.nombre(), s.telefono(), s.viaje(), IpCliente.de(peticion));
        return Response.status(Status.CREATED).entity(new ViajeDeInvitado(p.clave(), Viajes.dto(p.viaje(), true))).build();
    }

    @GET
    @Path("/viaje")
    @Transactional
    public Viajes.ViajeDto ver(@HeaderParam(CLAVE) String clave) {
        return Viajes.dto(Invitados.conClave(clave, false), true);
    }

    @POST
    @Path("/viaje/cancelar")
    @Transactional
    public Viajes.ViajeDto cancelar(@HeaderParam(CLAVE) String clave, Viajes.Motivo m) {
        Viaje v = Invitados.conClave(clave, true);
        viajes.cancelar(v, MensajeViaje.PASAJERO, m == null ? null : m.motivo(), null, null);
        return Viajes.dto(v, true);
    }

    @Inject
    Sos sos;

    /** SOS del pasajero sin cuenta. */
    @POST
    @Path("/viaje/sos")
    @Transactional
    public Viajes.ViajeDto sos(@HeaderParam(CLAVE) String clave, Sos.Activacion a) {
        Viaje v = Invitados.conClave(clave, true);
        sos.activar(v, MensajeViaje.PASAJERO, a, null, null);
        return Viajes.dto(v, true);
    }

    @POST
    @Path("/viaje/sos/cancelar")
    @Transactional
    public Viajes.ViajeDto cancelarSos(@HeaderParam(CLAVE) String clave) {
        Viaje v = Invitados.conClave(clave, true);
        sos.cancelar(v, MensajeViaje.PASAJERO, null, null);
        return Viajes.dto(v, true);
    }

    @POST
    @Path("/viaje/mensajes")
    @Transactional
    public Viajes.ViajeDto mensaje(@HeaderParam(CLAVE) String clave, @Valid @NotNull Viajes.Texto t) {
        Viaje v = Invitados.conClave(clave, false);
        viajes.mensaje(v, MensajeViaje.PASAJERO, t.texto());
        return Viajes.dto(v, true);
    }

    @Inject
    Opiniones opiniones;

    @POST
    @Path("/viaje/calificacion")
    @Transactional
    public Viajes.ViajeDto calificar(@HeaderParam(CLAVE) String clave, @Valid @NotNull Opiniones.NuevaCalificacion c) {
        Viaje v = Invitados.conClave(clave, true);
        opiniones.calificar(v, c);
        return Viajes.dto(v, true);
    }

    private static Negocio sitio(String slug) {
        return Negocio.visiblePorSlug(slug, false).orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe ese sitio."));
    }
}
