package mx.sierrasurenlinea.modulos.tianguis;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.AnuncioAdmin;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.AnuncioEdicion;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.CambioEstado;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.CategoriaDto;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.CategoriaEdicion;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.Pagina;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.ReporteAdmin;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.Resumen;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.VendedorAdmin;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.VendedorEdicion;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;

import java.util.List;

/**
 * Panel del tianguis: anuncios, moderación, categorías, vendedores y reportes. Lo usan el dueño
 * del sitio y el encargado del negocio «tianguis». Aquí solo se revisa el permiso y se traduce
 * HTTP; la lógica vive en {@link ModeracionTianguis} y {@link PadronTianguis}.
 */
@Path("/api/admin/tianguis")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({Rol.DUENO, Rol.ENCARGADO})
public class AdminTianguisResource {

    @Inject
    SesionActual sesion;

    @Inject
    ModeracionTianguis moderacion;

    @Inject
    PadronTianguis padron;

    public record Valor(boolean valor) {
    }

    /** Comprueba el permiso (dueño o encargado del tianguis) y devuelve el negocio. */
    private Negocio tianguis() {
        return sesion.negocioEditable(Tianguis.SLUG);
    }

    @GET
    @Path("/resumen")
    @Transactional
    public Resumen resumen() {
        tianguis();
        return moderacion.resumen();
    }

    // ---------------------------------------------------------------- Anuncios

    @GET
    @Path("/anuncios")
    @Transactional
    public Pagina<AnuncioAdmin> anuncios(@QueryParam("estado") String estado, @QueryParam("categoria") String categoria,
                                         @QueryParam("q") String q, @QueryParam("vendedor") Long vendedor,
                                         @QueryParam("page") @DefaultValue("0") int pagina,
                                         @QueryParam("size") @DefaultValue("30") int tamano) {
        tianguis();
        return moderacion.anuncios(new ModeracionTianguis.Filtros(estado, categoria, q, vendedor, pagina, tamano));
    }

    @GET
    @Path("/anuncios/{id}")
    @Transactional
    public AnuncioAdmin anuncioPorId(@PathParam("id") Long id) {
        tianguis();
        return moderacion.anuncio(id);
    }

    /** Alta desde el panel; con {@code publicar} queda publicado por 30 días de una vez. */
    @POST
    @Path("/anuncios")
    @Transactional
    public Response crear(@Valid @NotNull AnuncioEdicion e) {
        AnuncioAdmin a = moderacion.crear(tianguis(), e, sesion.usuario());
        return Response.status(Status.CREATED).entity(a).build();
    }

    /** Edición desde el panel: no cambia el estado (para eso está /estado). */
    @PUT
    @Path("/anuncios/{id}")
    @Transactional
    public AnuncioAdmin editar(@PathParam("id") Long id, @Valid @NotNull AnuncioEdicion e) {
        return moderacion.editar(tianguis(), id, e, sesion.usuario());
    }

    /** Publicar, pausar, marcar vendido, rechazar (con motivo)… con las transiciones válidas. */
    @PATCH
    @Path("/anuncios/{id}/estado")
    @Transactional
    public AnuncioAdmin cambiarEstado(@PathParam("id") Long id, @Valid @NotNull CambioEstado c) {
        return moderacion.cambiarEstado(tianguis(), id, c.estado(), c.motivo(), sesion.usuario());
    }

    @DELETE
    @Path("/anuncios/{id}")
    @Transactional
    public void borrar(@PathParam("id") Long id) {
        moderacion.borrar(tianguis(), id, sesion.usuario());
    }

    // ---------------------------------------------------------------- Categorías

    @GET
    @Path("/categorias")
    @Transactional
    public List<CategoriaDto> categorias() {
        tianguis();
        return padron.categorias();
    }

    @POST
    @Path("/categorias")
    @Transactional
    public Response crearCategoria(@Valid @NotNull CategoriaEdicion e) {
        CategoriaDto c = padron.crearCategoria(tianguis(), e, sesion.usuario());
        return Response.status(Status.CREATED).entity(c).build();
    }

    @PUT
    @Path("/categorias/{id}")
    @Transactional
    public CategoriaDto editarCategoria(@PathParam("id") Long id, @Valid @NotNull CategoriaEdicion e) {
        return padron.editarCategoria(tianguis(), id, e, sesion.usuario());
    }

    /** Solo si no tiene anuncios; si los tiene, se desactiva. */
    @DELETE
    @Path("/categorias/{id}")
    @Transactional
    public void borrarCategoria(@PathParam("id") Long id) {
        padron.borrarCategoria(tianguis(), id, sesion.usuario());
    }

    // ---------------------------------------------------------------- Vendedores

    @GET
    @Path("/vendedores")
    @Transactional
    public List<VendedorAdmin> vendedores(@QueryParam("q") String q) {
        tianguis();
        return padron.vendedores(q);
    }

    @POST
    @Path("/vendedores")
    @Transactional
    public Response crearVendedor(@Valid @NotNull VendedorEdicion e) {
        VendedorAdmin v = padron.crearVendedor(tianguis(), e, sesion.usuario());
        return Response.status(Status.CREATED).entity(v).build();
    }

    @PUT
    @Path("/vendedores/{id}")
    @Transactional
    public VendedorAdmin editarVendedor(@PathParam("id") Long id, @Valid @NotNull VendedorEdicion e) {
        return padron.editarVendedor(tianguis(), id, e, sesion.usuario());
    }

    /** Verificado: el administrador confirmó su WhatsApp a mano. */
    @PUT
    @Path("/vendedores/{id}/verificado")
    @Transactional
    public VendedorAdmin verificar(@PathParam("id") Long id, @NotNull Valor v) {
        return padron.verificar(tianguis(), id, v.valor(), sesion.usuario());
    }

    /** Bloquear: no puede publicar y sus anuncios se pausan; al desbloquear vuelven a revisión. */
    @PUT
    @Path("/vendedores/{id}/bloqueado")
    @Transactional
    public VendedorAdmin bloquear(@PathParam("id") Long id, @NotNull Valor v) {
        return padron.bloquear(tianguis(), id, v.valor(), sesion.usuario());
    }

    // ---------------------------------------------------------------- Reportes

    @GET
    @Path("/reportes")
    @Transactional
    public List<ReporteAdmin> reportes(@QueryParam("atendidos") @DefaultValue("false") boolean atendidos) {
        tianguis();
        return moderacion.reportes(atendidos);
    }

    /** Marca atendidos los reportes de un anuncio (p. ej. tras revisarlo y dejarlo como estaba). */
    @PUT
    @Path("/anuncios/{id}/reportes/atendidos")
    @Transactional
    public AnuncioAdmin atenderReportes(@PathParam("id") Long id) {
        return moderacion.atenderReportes(tianguis(), id, sesion.usuario());
    }

    /** Corre ya la revisión de vencimientos (la tarea diaria la hace sola). */
    @POST
    @Path("/vencimientos")
    @Transactional
    public Resumen vencerAhora() {
        tianguis();
        return moderacion.vencerAhora();
    }
}
