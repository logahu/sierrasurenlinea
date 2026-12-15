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
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.escolar.PersonalDtos.EdicionPersona;
import mx.sierrasurenlinea.modulos.escolar.PersonalDtos.GrupoACargo;
import mx.sierrasurenlinea.modulos.escolar.PersonalDtos.NuevaAsignacion;
import mx.sierrasurenlinea.modulos.escolar.PersonalDtos.NuevaContrasena;
import mx.sierrasurenlinea.modulos.escolar.PersonalDtos.NuevaPersona;
import mx.sierrasurenlinea.modulos.escolar.PersonalDtos.Persona;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;

import java.util.List;

/**
 * Personal de la escuela (maestros y caja) y lo que tiene a su cargo cada maestro. Lo administra el
 * encargado o el administrador; «mis grupos» lo pide además el maestro para su pantalla.
 */
@Path("/api/admin/negocios/{slug}/escolar/personal")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({Rol.DUENO, Rol.ENCARGADO})
public class AdminPersonalEscolarResource {

    @Inject
    AccesoEscolar acceso;

    @Inject
    PersonalEscolar personal;

    @GET
    @Transactional
    public List<Persona> listar(@PathParam("slug") String slug) {
        return personal.listar(acceso.administrar(slug));
    }

    @POST
    @Transactional
    public Response crear(@PathParam("slug") String slug, @Valid @NotNull NuevaPersona e) {
        return Response.status(Status.CREATED).entity(personal.crear(acceso.administrar(slug), e, acceso.usuario())).build();
    }

    @PUT
    @Path("/{id}")
    @Transactional
    public Persona editar(@PathParam("slug") String slug, @PathParam("id") Long id, @Valid @NotNull EdicionPersona e) {
        return personal.editar(acceso.administrar(slug), id, e, acceso.usuario());
    }

    @PUT
    @Path("/{id}/contrasena")
    @Transactional
    public void contrasena(@PathParam("slug") String slug, @PathParam("id") Long id, @Valid @NotNull NuevaContrasena e) {
        personal.cambiarContrasena(acceso.administrar(slug), id, e.nueva(), acceso.usuario());
    }

    @POST
    @Path("/{id}/asignaciones")
    @Transactional
    public Persona asignar(@PathParam("slug") String slug, @PathParam("id") Long id, @Valid @NotNull NuevaAsignacion e) {
        return personal.asignar(acceso.administrar(slug), id, e, acceso.usuario());
    }

    @DELETE
    @Path("/{id}/asignaciones/{asignacion}")
    @Transactional
    public Persona quitar(@PathParam("slug") String slug, @PathParam("id") Long id, @PathParam("asignacion") Long asignacion) {
        return personal.quitarAsignacion(acceso.administrar(slug), id, asignacion, acceso.usuario());
    }

    /** Los grupos que puede atender quien entra (el maestro, solo los suyos) con sus materias. */
    @GET
    @Path("/mis-grupos")
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO, Rol.MAESTRO})
    @Transactional
    public List<GrupoACargo> misGrupos(@PathParam("slug") String slug) {
        return personal.gruposACargo(acceso.comoPersonal(slug, Rol.MAESTRO), acceso.usuario());
    }
}
