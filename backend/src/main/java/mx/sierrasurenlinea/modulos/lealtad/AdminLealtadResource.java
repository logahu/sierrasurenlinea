package mx.sierrasurenlinea.modulos.lealtad;

import jakarta.annotation.security.RolesAllowed;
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
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.lealtad.LealtadDtos.Ajuste;
import mx.sierrasurenlinea.modulos.lealtad.LealtadDtos.CambioCanje;
import mx.sierrasurenlinea.modulos.lealtad.LealtadDtos.Configuracion;
import mx.sierrasurenlinea.modulos.lealtad.LealtadDtos.EdicionConfiguracion;
import mx.sierrasurenlinea.modulos.lealtad.LealtadDtos.EdicionRecompensa;
import mx.sierrasurenlinea.modulos.lealtad.LealtadDtos.MovimientoDto;
import mx.sierrasurenlinea.modulos.lealtad.LealtadDtos.RecompensaDto;
import mx.sierrasurenlinea.modulos.lealtad.LealtadDtos.ServicioGratis;
import mx.sierrasurenlinea.modulos.lealtad.LealtadDtos.Tarjeta;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;

import java.util.List;

/**
 * Programa de lealtad de un negocio, desde el panel: activarlo o apagarlo, las reglas de sellos y puntos,
 * el catálogo de premios, los canjes por entregar y la tarjeta de un cliente (servicio gratis y ajustes).
 * Lo usan el administrador y el encargado del negocio. Aquí solo se revisa el permiso y se traduce
 * HTTP; la lógica vive en {@link ProgramaLealtad}.
 */
@Path("/api/admin/negocios/{slug}/lealtad")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({Rol.DUENO, Rol.ENCARGADO})
public class AdminLealtadResource {

    @Inject
    SesionActual sesion;

    @Inject
    ProgramaLealtad programa;

    @GET
    @Transactional
    public Configuracion configuracion(@PathParam("slug") String slug) {
        return programa.configuracion(sesion.negocioEditable(slug));
    }

    @PUT
    @Transactional
    public Configuracion guardar(@PathParam("slug") String slug, @Valid @NotNull EdicionConfiguracion e) {
        return programa.guardar(sesion.negocioEditable(slug), e, sesion.usuario());
    }

    // ---------------------------------------------------------------- Premios

    @GET
    @Path("/recompensas")
    @Transactional
    public List<RecompensaDto> recompensas(@PathParam("slug") String slug) {
        return programa.recompensas(sesion.negocioEditable(slug));
    }

    @POST
    @Path("/recompensas")
    @Transactional
    public Response crearRecompensa(@PathParam("slug") String slug, @Valid @NotNull EdicionRecompensa e) {
        RecompensaDto r = programa.crearRecompensa(sesion.negocioEditable(slug), e, sesion.usuario());
        return Response.status(Status.CREATED).entity(r).build();
    }

    @PUT
    @Path("/recompensas/{id}")
    @Transactional
    public RecompensaDto editarRecompensa(@PathParam("slug") String slug, @PathParam("id") Long id,
                                          @Valid @NotNull EdicionRecompensa e) {
        return programa.editarRecompensa(sesion.negocioEditable(slug), id, e, sesion.usuario());
    }

    // ---------------------------------------------------------------- Canjes

    @GET
    @Path("/canjes")
    @Transactional
    public List<MovimientoDto> canjes(@PathParam("slug") String slug,
                                      @QueryParam("pendientes") @DefaultValue("true") boolean pendientes) {
        return programa.canjes(sesion.negocioEditable(slug), pendientes);
    }

    /** El negocio entrega el premio o cancela el canje (los puntos regresan al cliente). */
    @PUT
    @Path("/canjes/{id}")
    @Transactional
    public MovimientoDto cambiarCanje(@PathParam("slug") String slug, @PathParam("id") Long id,
                                      @Valid @NotNull CambioCanje c) {
        return programa.cambiarCanje(sesion.negocioEditable(slug), id, c.estado(), sesion.usuario());
    }

    // ---------------------------------------------------------------- Tarjeta de un cliente

    @GET
    @Path("/clientes/{telefono}")
    @Transactional
    public Tarjeta tarjeta(@PathParam("slug") String slug, @PathParam("telefono") String telefono) {
        return programa.tarjeta(sesion.negocioEditable(slug), telefono);
    }

    /** Aplica el servicio gratis que el cliente ya ganó (descuenta los sellos de la meta). */
    @POST
    @Path("/clientes/{telefono}/gratis")
    @Transactional
    public Tarjeta servicioGratis(@PathParam("slug") String slug, @PathParam("telefono") String telefono,
                                  @Valid @NotNull ServicioGratis g) {
        return programa.servicioGratis(sesion.negocioEditable(slug), telefono, g, sesion.usuario());
    }

    @POST
    @Path("/clientes/{telefono}/ajuste")
    @Transactional
    public Tarjeta ajuste(@PathParam("slug") String slug, @PathParam("telefono") String telefono,
                          @Valid @NotNull Ajuste a) {
        return programa.ajuste(sesion.negocioEditable(slug), telefono, a, sesion.usuario());
    }
}
