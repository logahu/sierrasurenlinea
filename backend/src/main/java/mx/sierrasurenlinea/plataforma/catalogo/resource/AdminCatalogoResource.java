package mx.sierrasurenlinea.plataforma.catalogo.resource;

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
import mx.sierrasurenlinea.plataforma.catalogo.CatalogoDeNegocio;
import mx.sierrasurenlinea.plataforma.catalogo.dto.CatalogoAdminDtos.CategoriaAdminDto;
import mx.sierrasurenlinea.plataforma.catalogo.dto.CatalogoAdminDtos.CategoriaEdicion;
import mx.sierrasurenlinea.plataforma.catalogo.dto.CatalogoAdminDtos.Disponibilidad;
import mx.sierrasurenlinea.plataforma.catalogo.dto.CatalogoAdminDtos.ProductoAdminDto;
import mx.sierrasurenlinea.plataforma.catalogo.dto.CatalogoAdminDtos.ProductoEdicion;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;

import java.util.List;

/**
 * Catálogo de un negocio desde el panel: categorías y productos (en Encarguitos, sus
 * tarifas por zona). Nada se borra: un producto se oculta con {@code disponible = false}
 * y se puede volver a mostrar. El dueño puede con todos; el encargado, con el suyo. Aquí solo se
 * revisa el permiso y se traduce HTTP; la lógica vive en {@link CatalogoDeNegocio}.
 */
@Path("/api/admin/negocios/{slug}")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({Rol.DUENO, Rol.ENCARGADO})
public class AdminCatalogoResource {

    @Inject
    SesionActual sesion;

    @Inject
    CatalogoDeNegocio catalogo;

    // ---------------------------------------------------------------- Categorías

    @GET
    @Path("/categorias")
    public List<CategoriaAdminDto> categorias(@PathParam("slug") String slug) {
        return catalogo.categorias(sesion.negocioEditable(slug));
    }

    @POST
    @Path("/categorias")
    @Transactional
    public Response crearCategoria(@PathParam("slug") String slug, @Valid @NotNull CategoriaEdicion e) {
        CategoriaAdminDto c = catalogo.crearCategoria(sesion.negocioEditable(slug), e, sesion.usuario());
        return Response.status(Status.CREATED).entity(c).build();
    }

    /** El slug no cambia al renombrar, para no romper enlaces que ya se compartieron. */
    @PUT
    @Path("/categorias/{id}")
    @Transactional
    public CategoriaAdminDto editarCategoria(@PathParam("slug") String slug, @PathParam("id") Long id,
                                             @Valid @NotNull CategoriaEdicion e) {
        return catalogo.editarCategoria(sesion.negocioEditable(slug), id, e, sesion.usuario());
    }

    /** Solo si ya no tiene productos (409 si los tiene). */
    @DELETE
    @Path("/categorias/{id}")
    @Transactional
    public Response eliminarCategoria(@PathParam("slug") String slug, @PathParam("id") Long id) {
        catalogo.eliminarCategoria(sesion.negocioEditable(slug), id, sesion.usuario());
        return Response.noContent().build();
    }

    // ---------------------------------------------------------------- Productos

    /** Todos, también los ocultos, ordenados por categoría y nombre. */
    @GET
    @Path("/productos")
    public List<ProductoAdminDto> productos(@PathParam("slug") String slug) {
        return catalogo.productos(sesion.negocioEditable(slug));
    }

    @GET
    @Path("/productos/{id}")
    public ProductoAdminDto producto(@PathParam("slug") String slug, @PathParam("id") Long id) {
        return catalogo.producto(sesion.negocioEditable(slug), id);
    }

    @POST
    @Path("/productos")
    @Transactional
    public Response crearProducto(@PathParam("slug") String slug, @Valid @NotNull ProductoEdicion e) {
        ProductoAdminDto p = catalogo.crearProducto(sesion.negocioEditable(slug), e, sesion.usuario());
        return Response.status(Status.CREATED).entity(p).build();
    }

    @PUT
    @Path("/productos/{id}")
    @Transactional
    public ProductoAdminDto editarProducto(@PathParam("slug") String slug, @PathParam("id") Long id,
                                           @Valid @NotNull ProductoEdicion e) {
        return catalogo.editarProducto(sesion.negocioEditable(slug), id, e, sesion.usuario());
    }

    /** Solo si nunca se pidió (409 si ya está en pedidos o citas: entonces se oculta). */
    @DELETE
    @Path("/productos/{id}")
    @Transactional
    public Response eliminarProducto(@PathParam("slug") String slug, @PathParam("id") Long id) {
        catalogo.eliminarProducto(sesion.negocioEditable(slug), id, sesion.usuario());
        return Response.noContent().build();
    }

    /** Mostrar u ocultar con un toque desde la lista. */
    @PUT
    @Path("/productos/{id}/disponible")
    @Transactional
    public ProductoAdminDto cambiarDisponible(@PathParam("slug") String slug, @PathParam("id") Long id,
                                              @NotNull Disponibilidad d) {
        return catalogo.cambiarDisponible(sesion.negocioEditable(slug), id, d.disponible(), sesion.usuario());
    }
}
