package mx.sierrasurenlinea.modulos.pedidos;

import io.vertx.core.http.HttpServerRequest;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.pedidos.PedidoDtos.NuevoPedido;
import mx.sierrasurenlinea.modulos.pedidos.PedidoDtos.PedidoCarrito;
import mx.sierrasurenlinea.modulos.pedidos.RegistroDePedidos.Solicitante;
import mx.sierrasurenlinea.plataforma.clientes.SesionCliente;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.comun.LimitePedidos;

/**
 * El sitio registra aquí cada pedido (solo clientes con cuenta) antes de abrir WhatsApp. Devuelve el folio, que
 * va en el mensaje; el pedido aparece al momento en el panel y avisa por push al administrador, al encargado
 * del negocio y a sus repartidores (y a los repartidores generales si es a domicilio).
 *
 * <p>Aquí solo va lo de HTTP (límite por IP y sesión del cliente); el registro vive en {@link RegistroDePedidos}.
 */
@Path("/api/pedidos")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class PedidoResource {

    @Inject
    RegistroDePedidos registro;

    @Inject
    LimitePedidos limite;

    @Inject
    SesionCliente sesionCliente;

    @Context
    HttpServerRequest peticion;

    /** Encargos de Encarguitos (mandados, viajes y comida). */
    @POST
    @RolesAllowed(SesionCliente.ROL)
    public Response registrar(@Valid @NotNull NuevoPedido req) {
        Solicitante s = solicitante(req.nombre(), req.telefono());
        return Response.status(Status.CREATED).entity(registro.encargo(req, s)).build();
    }

    /**
     * Pedido con carrito de cualquier negocio que vende o renta. Los precios y nombres se
     * toman del catálogo (no del navegador) y el total se calcula en el servidor.
     */
    @POST
    @Path("/carrito")
    @RolesAllowed(SesionCliente.ROL)
    public Response registrarCarrito(@Valid @NotNull PedidoCarrito req) {
        Solicitante s = solicitante(req.nombre(), req.telefono());
        return Response.status(Status.CREATED).entity(registro.carrito(req, s)).build();
    }

    /** Quién pide (la cuenta con sesión), después de revisar que no pida demasiado seguido desde su IP. */
    private Solicitante solicitante(String nombre, String telefono) {
        if (!limite.permitir(ip())) {
            throw Errores.de(429, "Hiciste muchos pedidos seguidos. Espera unos minutos o escríbenos por WhatsApp.");
        }
        return Solicitante.de(sesionCliente.cliente(), nombre, telefono);
    }

    private String ip() {
        if (peticion == null) {
            return null;
        }
        String reenviada = peticion.getHeader("X-Forwarded-For");
        if (reenviada != null && !reenviada.isBlank()) {
            return reenviada.split(",")[0].trim();
        }
        return peticion.remoteAddress() == null ? null : peticion.remoteAddress().host();
    }
}
