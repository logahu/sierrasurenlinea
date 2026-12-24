package mx.sierrasurenlinea.plataforma.pantallas;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.util.List;

/**
 * Las pantallas para TV de un negocio, desde el panel. Las crean y cancelan el administrador y el
 * encargado; en un sitio de taxis, también la base (es quien la va a mirar).
 */
@Path("/api/admin/pantallas/{slug}/{modulo:agenda|taxis}")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({Rol.DUENO, Rol.ENCARGADO, Rol.BASE})
public class PantallasResource {

    @Inject
    SesionActual sesion;

    @Inject
    Pantallas pantallas;

    public record NuevaPantalla(@NotBlank(message = "Ponle un nombre, por ejemplo «TV de recepción».")
                                @Size(max = 60, message = "El nombre es de máximo 60 letras.") String nombre) {
    }

    @GET
    @Transactional
    public List<Pantallas.Pantalla> lista(@PathParam("slug") String slug, @PathParam("modulo") String modulo) {
        return pantallas.activas(negocio(slug, modulo), modulo);
    }

    @POST
    @Transactional
    public Response crear(@PathParam("slug") String slug, @PathParam("modulo") String modulo, @Valid @NotNull NuevaPantalla p) {
        return Response.status(Status.CREATED)
                .entity(pantallas.crear(negocio(slug, modulo), modulo, p.nombre(), sesion.usuario())).build();
    }

    @DELETE
    @Path("/{id}")
    @Transactional
    public void cancelar(@PathParam("slug") String slug, @PathParam("modulo") String modulo, @PathParam("id") Long id) {
        pantallas.cancelar(negocio(slug, modulo), modulo, id, sesion.usuario());
    }

    private Negocio negocio(String slug, String modulo) {
        Usuario u = sesion.usuario();
        Negocio n = Negocio.porSlug(slug).orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe el negocio " + slug + "."));
        boolean suBase = Rol.BASE.equals(u.rol) && Modulo.TAXIS.equals(modulo) && u.negocio != null && u.negocio.id.equals(n.id);
        if (!suBase && !u.puedeEditar(n)) {
            throw Errores.de(Status.FORBIDDEN, "Solo puedes ver tu negocio.");
        }
        if (!n.tieneModulo(modulo)) {
            throw Errores.de(Status.CONFLICT, n.nombre + (Modulo.TAXIS.equals(modulo) ? " no es un sitio de taxis."
                    : " no tiene prendida la agenda de citas."));
        }
        return n;
    }
}
