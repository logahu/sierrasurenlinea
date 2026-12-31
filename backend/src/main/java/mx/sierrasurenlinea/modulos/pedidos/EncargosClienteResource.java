package mx.sierrasurenlinea.modulos.pedidos;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import mx.sierrasurenlinea.modulos.pedidos.Encargos.EncargoDto;
import mx.sierrasurenlinea.plataforma.clientes.SesionCliente;

import java.util.List;

/** «Tu encargo»: en qué va, quién lo lleva y cancelar antes de que lo acepten. */
@Path("/api/clientes/encargos")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed(SesionCliente.ROL)
public class EncargosClienteResource {

    @Inject
    SesionCliente sesion;

    @Inject
    Encargos encargos;

    @GET
    @Transactional
    public List<EncargoDto> enCurso(@QueryParam("negocio") String negocio) {
        return encargos.enCurso(sesion.cliente(), negocio);
    }

    @GET
    @Path("/{id}")
    @Transactional
    public EncargoDto ver(@PathParam("id") Long id) {
        return encargos.ver(sesion.cliente(), id);
    }

    @POST
    @Path("/{id}/cancelar")
    @Transactional
    public EncargoDto cancelar(@PathParam("id") Long id) {
        return encargos.cancelar(sesion.cliente(), id);
    }
}
