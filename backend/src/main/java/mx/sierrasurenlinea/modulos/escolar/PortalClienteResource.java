package mx.sierrasurenlinea.modulos.escolar;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import mx.sierrasurenlinea.modulos.escolar.PortalDtos.IrAPagar;
import mx.sierrasurenlinea.modulos.escolar.PortalDtos.MiEscuela;
import mx.sierrasurenlinea.modulos.escolar.PortalDtos.PagarEnLinea;
import mx.sierrasurenlinea.modulos.escolar.PortalDtos.PortalHijo;
import mx.sierrasurenlinea.modulos.escolar.PortalDtos.Vinculacion;
import mx.sierrasurenlinea.plataforma.clientes.SesionCliente;

/** Portal de padres, del lado del cliente del sitio. La lógica vive en {@link PortalDePadres}. */
@Path("/api/clientes/yo/escuela")
@RolesAllowed(SesionCliente.ROL)
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class PortalClienteResource {

    @Inject
    SesionCliente sesion;

    @Inject
    PortalDePadres portal;

    @GET
    @Transactional
    public MiEscuela miEscuela() {
        return portal.miEscuela(sesion.cliente());
    }

    @POST
    @Path("/vincular")
    @Transactional
    public MiEscuela vincular(@Valid @NotNull Vinculacion v) {
        return portal.vincular(sesion.cliente(), v.codigo());
    }

    @GET
    @Path("/hijos/{alumno}")
    @Transactional
    public PortalHijo hijo(@PathParam("alumno") Long alumno) {
        return portal.hijo(sesion.cliente(), alumno);
    }

    @POST
    @Path("/hijos/{alumno}/pago")
    @Transactional
    public IrAPagar pagar(@PathParam("alumno") Long alumno, @Valid @NotNull PagarEnLinea p) {
        return new IrAPagar(portal.pagar(sesion.cliente(), alumno, p.cargos()));
    }

    @POST
    @Path("/avisos/{id}/leido")
    @Transactional
    public void leido(@PathParam("id") Long id) {
        portal.marcarLeida(sesion.cliente(), id);
    }
}
