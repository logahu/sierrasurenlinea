package mx.sierrasurenlinea.modulos.agenda;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.AgendaDto;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.CambioRetoque;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.RetoqueDto;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.BloqueoDto;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.CambioHorario;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.CitaDto;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.Configuracion;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.EdicionConfiguracion;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.NuevoBloqueo;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.ResultadoBloqueo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.util.List;

/**
 * Agenda en el panel. El encargado (y el administrador) ve todas las citas del negocio; el
 * empleado, solo las suyas. También aquí se configura el horario de citas. Aquí solo se revisa el
 * permiso y se traduce HTTP; la lógica vive en {@link PanelAgenda}.
 */
@Path("/api/admin/agenda")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({Rol.DUENO, Rol.ENCARGADO, Rol.EMPLEADO})
public class AdminAgendaResource {

    @Inject
    SesionActual sesion;

    @Inject
    PanelAgenda agenda;

    /**
     * Citas desde {@code desde} durante {@code dias} días (sin las canceladas).
     *
     * @param negocio solo para el administrador; el encargado y el empleado ven el suyo
     */
    @GET
    @Transactional
    public AgendaDto citas(@QueryParam("negocio") String negocio, @QueryParam("desde") String desde,
                           @QueryParam("dias") @DefaultValue("1") int dias) {
        Usuario u = sesion.usuario();
        return agenda.citas(negocioDe(u, negocio), u, desde, dias);
    }

    /** Días y horas sin servicio de hoy en adelante, con cuántas citas caen en cada uno. */
    @GET
    @Path("/negocios/{slug}/bloqueos")
    @Transactional
    public List<BloqueoDto> bloqueos(@PathParam("slug") String slug) {
        return agenda.bloqueos(sesion.negocioEditable(slug));
    }

    /** Bloquea días u horas; si ya hay citas ahí y no viene {@code confirmar}, no guarda y dice cuáles. */
    @POST
    @Path("/negocios/{slug}/bloqueos")
    @Transactional
    public ResultadoBloqueo bloquear(@PathParam("slug") String slug, @Valid @NotNull NuevoBloqueo b) {
        return agenda.bloquear(sesion.negocioEditable(slug), b, sesion.usuario());
    }

    /** El encargado mueve una cita a otro día, hora o persona. */
    @PUT
    @Path("/citas/{pedidoId}/horario")
    @Transactional
    public CitaDto reprogramar(@PathParam("pedidoId") Long pedidoId, @Valid @NotNull CambioHorario c) {
        return agenda.reprogramar(pedidoId, c, sesion.usuario());
    }

    @DELETE
    @Path("/negocios/{slug}/bloqueos/{id}")
    @Transactional
    public void quitarBloqueo(@PathParam("slug") String slug, @PathParam("id") Long id) {
        agenda.quitarBloqueo(sesion.negocioEditable(slug), id, sesion.usuario());
    }

    @GET
    @Path("/negocios/{slug}/configuracion")
    public Configuracion configuracion(@PathParam("slug") String slug) {
        return agenda.configuracion(sesion.negocioEditable(slug));
    }

    @PUT
    @Path("/negocios/{slug}/configuracion")
    @Transactional
    public Configuracion guardar(@PathParam("slug") String slug, @Valid @NotNull EdicionConfiguracion c) {
        return agenda.guardarConfiguracion(sesion.negocioEditable(slug), c, sesion.usuario());
    }

    /** Los servicios con cada cuántos días se invita al cliente a volver (aviso de retoque por WhatsApp). */
    @GET
    @Path("/negocios/{slug}/retoques")
    @Transactional
    public List<RetoqueDto> retoques(@PathParam("slug") String slug) {
        return agenda.retoques(sesion.negocioEditable(slug));
    }

    @PUT
    @Path("/negocios/{slug}/retoques/{productoId}")
    @Transactional
    public RetoqueDto cambiarRetoque(@PathParam("slug") String slug, @PathParam("productoId") Long productoId,
                                     @Valid @NotNull CambioRetoque c) {
        return agenda.cambiarRetoque(sesion.negocioEditable(slug), productoId, c, sesion.usuario());
    }

    /** El administrador elige el negocio; el encargado y el empleado ven el suyo. */
    private Negocio negocioDe(Usuario u, String slug) {
        if (u.esDueno()) {
            if (slug == null || slug.isBlank()) {
                throw Errores.de(Status.BAD_REQUEST, "Elige el negocio.");
            }
            return Negocio.porSlug(slug).orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe ese negocio."));
        }
        if (u.negocio == null) {
            throw Errores.de(Status.FORBIDDEN, "No tienes un negocio asignado.");
        }
        return u.negocio;
    }
}
