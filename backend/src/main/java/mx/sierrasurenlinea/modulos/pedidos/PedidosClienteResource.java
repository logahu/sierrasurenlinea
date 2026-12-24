package mx.sierrasurenlinea.modulos.pedidos;

import mx.sierrasurenlinea.plataforma.ordenes.Pedido;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.clientes.SesionCliente;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** «Mis pedidos» del cliente con sesión (antes en ClienteResource; misma ruta). */
@Path("/api/clientes")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed(SesionCliente.ROL)
public class PedidosClienteResource {

    @Inject
    SesionCliente sesion;

    public record MiPedido(Long id, String folio, String negocioNombre, String tipo, String modo, String entrega,
                           String entregar, String cuando, BigDecimal totalEstimado, String estado, Instant creado,
                           BigDecimal lat, BigDecimal lng, String negocioSlug) {
    }

    /** Sus pedidos, del más reciente al más viejo. */
    @GET
    @Path("/pedidos")
    public List<MiPedido> pedidos() {
        Cliente c = sesion.cliente();
        return Pedido.<Pedido>find("select p from Pedido p join fetch p.negocio where p.cliente = ?1 order by p.creado desc", c)
                .page(0, 50).list().stream()
                .map(p -> new MiPedido(p.id, p.folio, p.negocio.nombre, p.tipo, p.modo,
                        p.entrega == null ? Pedido.DOMICILIO : p.entrega, p.entregar, p.cuando, p.totalEstimado,
                        p.estado, p.creado, p.lat, p.lng, p.negocio.slug))
                .toList();
    }
}
