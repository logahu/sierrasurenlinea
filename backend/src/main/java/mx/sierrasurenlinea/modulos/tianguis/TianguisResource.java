package mx.sierrasurenlinea.modulos.tianguis;

import io.vertx.core.http.HttpServerRequest;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.AnuncioDetalle;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.AnuncioResumen;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.CategoriaDto;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.Gestion;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.Pagina;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.PermisoFoto;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.Publicacion;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.Reporte;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.SolicitudFoto;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.SesionCliente;
import mx.sierrasurenlinea.plataforma.comun.Errores;

import java.math.BigDecimal;
import java.util.List;

/**
 * API pública del Tianguis Sierra Sur: catálogo (fase 1) y publicación sin cuenta con enlace
 * privado de gestión y reportes (fase 2). Respeta el estado del negocio «tianguis»: en pruebas,
 * solo los clientes probadores lo ven. Aquí solo va lo de HTTP (quién lo puede ver y la IP);
 * la lógica vive en {@link CatalogoTianguis} y {@link PublicacionesTianguis}.
 */
@Path("/api/tianguis")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class TianguisResource {

    @Inject
    SesionCliente sesionCliente;

    @Inject
    CatalogoTianguis catalogo;

    @Inject
    PublicacionesTianguis publicaciones;

    @Context
    HttpServerRequest peticion;

    /** El tianguis, si lo puede ver quien pregunta. */
    private Negocio abierto() {
        return Negocio.visiblePorSlug(Tianguis.SLUG, sesionCliente.esProbador())
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "El tianguis todavía no está abierto."));
    }

    /** Categorías activas con cuántos anuncios visibles tiene cada una. */
    @GET
    @Path("/categorias")
    @Transactional
    public List<CategoriaDto> categorias() {
        abierto();
        return catalogo.categorias();
    }

    /** Anuncios visibles con filtros combinables (ver {@link CatalogoTianguis#anuncios}). */
    @GET
    @Path("/anuncios")
    @Transactional
    public Pagina<AnuncioResumen> anuncios(@QueryParam("q") String q, @QueryParam("categoria") String categoria,
                                           @QueryParam("condicion") String condicion,
                                           @QueryParam("tipo") String tipo,
                                           @QueryParam("precioMin") BigDecimal precioMin,
                                           @QueryParam("precioMax") BigDecimal precioMax,
                                           @QueryParam("orden") @DefaultValue("recientes") String orden,
                                           @QueryParam("page") @DefaultValue("0") int pagina,
                                           @QueryParam("size") @DefaultValue("24") int tamano) {
        abierto();
        return catalogo.anuncios(new CatalogoTianguis.Filtros(q, categoria, condicion, tipo, precioMin, precioMax,
                orden, pagina, tamano));
    }

    /** Ficha de un anuncio visible; cuenta la visita. Lo demás (pendiente, pausado…) es 404. */
    @GET
    @Path("/anuncios/{id}")
    @Transactional
    public AnuncioDetalle anuncio(@PathParam("id") Long id) {
        abierto();
        return catalogo.ficha(id);
    }

    // ---------------------------------------------------------------- Fase 2: publicar sin cuenta

    /** Permiso para subir una foto del anuncio directo a R2 (sin cuenta; limitado por IP). */
    @POST
    @Path("/fotos")
    @Transactional
    public PermisoFoto permisoFoto(@Valid @NotNull SolicitudFoto s) {
        Negocio t = abierto();
        return publicaciones.permisoFoto(t, s.tipo(), s.bytes(), Tianguis.ip(peticion));
    }

    /** Publica sin cuenta: queda PENDIENTE hasta que lo apruebe el moderador. */
    @POST
    @Path("/anuncios")
    @Transactional
    public Response publicar(@Valid @NotNull Publicacion p) {
        abierto();
        return Response.status(Status.CREATED).entity(publicaciones.publicar(p, Tianguis.ip(peticion))).build();
    }

    /** Lo que ve el vendedor en su enlace privado: estado, motivo de rechazo y qué puede hacer. */
    @GET
    @Path("/gestion/{token}")
    @Transactional
    public Gestion gestion(@PathParam("token") String token) {
        return publicaciones.gestion(token);
    }

    /** El vendedor corrige su anuncio: vuelve a revisión (PENDIENTE). */
    @PUT
    @Path("/gestion/{token}")
    @Transactional
    public Gestion editar(@PathParam("token") String token, @Valid @NotNull Publicacion p) {
        return publicaciones.editar(token, p);
    }

    /** vendido, pausar, reanudar o renovar (30 días más, máximo 3 veces). */
    @POST
    @Path("/gestion/{token}/{accion}")
    @Transactional
    public Gestion accion(@PathParam("token") String token, @PathParam("accion") String accion) {
        return publicaciones.accion(token, accion);
    }

    /** Reportar un anuncio visible. Con 3 reportes sin atender, se pausa hasta que lo revisen. */
    @POST
    @Path("/anuncios/{id}/reportes")
    @Transactional
    public Response reportar(@PathParam("id") Long id, @Valid @NotNull Reporte r) {
        abierto();
        publicaciones.reportar(id, r, Tianguis.ip(peticion));
        return Response.status(Status.CREATED).build();
    }
}
