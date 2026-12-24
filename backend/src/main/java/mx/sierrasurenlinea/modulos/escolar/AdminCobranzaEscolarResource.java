package mx.sierrasurenlinea.modulos.escolar;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.Adeudo;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.BecaDto;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.CancelacionPago;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.ConceptoDto;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.ConfigCobranza;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.EdicionBeca;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.EdicionConcepto;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.EstadoDeCuenta;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.GeneracionDeCargos;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.NuevoCargo;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.NuevoPago;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.PagoDto;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.PagoEnLineaDto;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.Recibo;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.ResultadoGeneracion;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;

import java.util.List;

/**
 * Cobranza de una escuela desde el panel: reglas (día límite y recargo), conceptos, becas, cargos,
 * pagos en caja, estado de cuenta de un alumno y adeudos. Para el administrador y el encargado de
 * una escuela con el módulo escolar. La lógica vive en {@link Cobranza}.
 */
@Path("/api/admin/negocios/{slug}/escolar/cobranza")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({Rol.DUENO, Rol.ENCARGADO})
public class AdminCobranzaEscolarResource {

    @Inject
    SesionActual sesion;

    @Inject
    Cobranza cobranza;

    @Inject
    AccesoEscolar acceso;

    private Negocio escuela(String slug) {
        return ConfiguracionEscolar.exigirModulo(sesion.negocioEditable(slug));
    }

    @GET
    @Path("/reglas")
    @Transactional
    public ConfigCobranza reglas(@PathParam("slug") String slug) {
        return cobranza.configuracion(escuela(slug));
    }

    @PUT
    @Path("/reglas")
    @Transactional
    public ConfigCobranza guardarReglas(@PathParam("slug") String slug, @Valid @NotNull ConfigCobranza e) {
        return cobranza.guardarConfiguracion(escuela(slug), e, sesion.usuario());
    }

    // ---------------------------------------------------------------- Conceptos

    @GET
    @Path("/conceptos")
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO, Rol.CAJA})
    @Transactional
    public List<ConceptoDto> conceptos(@PathParam("slug") String slug) {
        return cobranza.conceptos(acceso.comoPersonal(slug, Rol.CAJA));
    }

    @POST
    @Path("/conceptos")
    @Transactional
    public Response crearConcepto(@PathParam("slug") String slug, @Valid @NotNull EdicionConcepto e) {
        ConceptoDto c = cobranza.crearConcepto(escuela(slug), e, sesion.usuario());
        return Response.status(Status.CREATED).entity(c).build();
    }

    @PUT
    @Path("/conceptos/{id}")
    @Transactional
    public ConceptoDto editarConcepto(@PathParam("slug") String slug, @PathParam("id") Long id,
                                      @Valid @NotNull EdicionConcepto e) {
        return cobranza.editarConcepto(escuela(slug), id, e, sesion.usuario());
    }

    // ---------------------------------------------------------------- Cargos y becas

    @POST
    @Path("/cargos/generar")
    @Transactional
    public ResultadoGeneracion generar(@PathParam("slug") String slug, @Valid @NotNull GeneracionDeCargos e) {
        return cobranza.generarCargos(escuela(slug), e, sesion.usuario());
    }

    @PUT
    @Path("/alumnos/{id}/beca")
    @Transactional
    public BecaDto beca(@PathParam("slug") String slug, @PathParam("id") Long id, @Valid @NotNull EdicionBeca e) {
        return cobranza.guardarBeca(escuela(slug), id, e, sesion.usuario());
    }

    @GET
    @Path("/alumnos/{id}")
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO, Rol.CAJA})
    @Transactional
    public EstadoDeCuenta estadoDeCuenta(@PathParam("slug") String slug, @PathParam("id") Long id) {
        return cobranza.estadoDeCuenta(acceso.comoPersonal(slug, Rol.CAJA), id);
    }

    @POST
    @Path("/alumnos/{id}/cargos")
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO, Rol.CAJA})
    @Transactional
    public EstadoDeCuenta cargar(@PathParam("slug") String slug, @PathParam("id") Long id, @Valid @NotNull NuevoCargo e) {
        return cobranza.cargar(acceso.comoPersonal(slug, Rol.CAJA), id, e, acceso.usuario());
    }

    @POST
    @Path("/alumnos/{id}/cargos/{cargo}/cancelar")
    @Transactional
    public EstadoDeCuenta cancelarCargo(@PathParam("slug") String slug, @PathParam("id") Long id,
                                        @PathParam("cargo") Long cargo) {
        return cobranza.cancelarCargo(escuela(slug), id, cargo, sesion.usuario());
    }

    // ---------------------------------------------------------------- Pagos y adeudos

    @POST
    @Path("/alumnos/{id}/pagos")
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO, Rol.CAJA})
    @Transactional
    public Response pagar(@PathParam("slug") String slug, @PathParam("id") Long id, @Valid @NotNull NuevoPago e) {
        PagoDto p = cobranza.registrarPago(acceso.comoPersonal(slug, Rol.CAJA), id, e, acceso.usuario());
        return Response.status(Status.CREATED).entity(p).build();
    }

    @POST
    @Path("/pagos/{id}/cancelar")
    @Transactional
    public PagoDto cancelarPago(@PathParam("slug") String slug, @PathParam("id") Long id,
                                @Valid @NotNull CancelacionPago e) {
        return cobranza.cancelarPago(escuela(slug), id, e.motivo(), sesion.usuario());
    }

    @GET
    @Path("/pagos/{id}/recibo")
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO, Rol.CAJA})
    @Transactional
    public Recibo recibo(@PathParam("slug") String slug, @PathParam("id") Long id) {
        return cobranza.recibo(acceso.comoPersonal(slug, Rol.CAJA), id);
    }

    @GET
    @Path("/pagos-en-linea")
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO, Rol.CAJA})
    @Transactional
    public List<PagoEnLineaDto> pagosEnLinea(@PathParam("slug") String slug) {
        return cobranza.pagosEnLinea(acceso.comoPersonal(slug, Rol.CAJA));
    }

    @GET
    @Path("/adeudos")
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO, Rol.CAJA})
    @Transactional
    public List<Adeudo> adeudos(@PathParam("slug") String slug) {
        return cobranza.adeudos(acceso.comoPersonal(slug, Rol.CAJA));
    }
}
