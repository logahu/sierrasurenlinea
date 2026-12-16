package mx.sierrasurenlinea.modulos.escolar;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.escolar.PortalDtos.CircularDto;
import mx.sierrasurenlinea.modulos.escolar.PortalDtos.DetalleCircular;
import mx.sierrasurenlinea.modulos.escolar.PortalDtos.InvitacionPortal;
import mx.sierrasurenlinea.modulos.escolar.PortalDtos.NuevaCircular;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;

import java.util.List;

/**
 * Circulares e invitaciones al portal de padres desde el panel. Un maestro solo publica a sus grupos
 * y solo ve las circulares que él publicó; las invitaciones son de quien administra la escuela.
 */
@Path("/api/admin/negocios/{slug}/escolar")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({Rol.DUENO, Rol.ENCARGADO, Rol.MAESTRO})
public class AdminCircularesResource {

    @Inject
    AccesoEscolar acceso;

    @Inject
    Circulares circulares;

    @Inject
    PortalDePadres portal;

    private Negocio escuela(String slug) {
        return acceso.comoPersonal(slug, Rol.MAESTRO);
    }

    @GET
    @Path("/circulares")
    @Transactional
    public List<CircularDto> listar(@PathParam("slug") String slug) {
        Negocio n = escuela(slug);
        return circulares.listar(n, acceso.esMaestro() ? acceso.usuario() : null);
    }

    @POST
    @Path("/circulares")
    @Transactional
    public Response publicar(@PathParam("slug") String slug, @Valid @NotNull NuevaCircular e) {
        Negocio n = escuela(slug);
        if (acceso.esMaestro()) {
            if (!Circular.GRUPO.equalsIgnoreCase(e.alcance()) || e.grupoId() == null) {
                throw Errores.de(Status.FORBIDDEN, "Como maestro puedes mandar circulares solo a tus grupos.");
            }
            acceso.exigirGrupo(ConfiguracionEscolar.grupo(n, e.grupoId()));
        }
        return Response.status(Status.CREATED).entity(circulares.publicar(n, e, acceso.usuario())).build();
    }

    @GET
    @Path("/circulares/{id}")
    @Transactional
    public DetalleCircular detalle(@PathParam("slug") String slug, @PathParam("id") Long id) {
        Negocio n = escuela(slug);
        exigirSuya(n, id);
        return circulares.detalle(n, id);
    }

    @POST
    @Path("/circulares/{id}/retirar")
    @Transactional
    public CircularDto retirar(@PathParam("slug") String slug, @PathParam("id") Long id) {
        Negocio n = escuela(slug);
        exigirSuya(n, id);
        return circulares.retirar(n, id, acceso.usuario());
    }

    private void exigirSuya(Negocio n, Long id) {
        Circular c = Circulares.circular(n, id);
        if (acceso.esMaestro() && (c.usuario == null || !c.usuario.id.equals(acceso.usuario().id))) {
            throw Errores.de(Status.FORBIDDEN, "Solo puedes ver las circulares que tú publicaste.");
        }
    }

    @POST
    @Path("/tutores/{tutor}/invitacion")
    @Transactional
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO})
    public InvitacionPortal invitar(@PathParam("slug") String slug, @PathParam("tutor") Long tutor) {
        return portal.invitar(acceso.administrar(slug), tutor, acceso.usuario());
    }

    @DELETE
    @Path("/tutores/{tutor}/acceso")
    @Transactional
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO})
    public void quitarAcceso(@PathParam("slug") String slug, @PathParam("tutor") Long tutor) {
        portal.quitarAcceso(acceso.administrar(slug), tutor, acceso.usuario());
    }
}
