package mx.sierrasurenlinea.plataforma.catalogo.resource;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import mx.sierrasurenlinea.plataforma.catalogo.dto.ProductoDto;
import mx.sierrasurenlinea.plataforma.catalogo.model.Producto;

import java.util.List;

@Path("/api/productos")
@Produces(MediaType.APPLICATION_JSON)
public class ProductoResource {

    @jakarta.inject.Inject
    mx.sierrasurenlinea.plataforma.clientes.SesionCliente sesionCliente;


    /** Todos los productos disponibles de todos los negocios. */
    @GET
    public List<ProductoDto> listar() {
        return Producto.disponibles(sesionCliente.esProbador()).stream().map(ProductoDto::de).toList();
    }

    @GET
    @Path("/{id}")
    public ProductoDto obtener(@PathParam("id") Long id) {
        Producto p = Producto.buscarCompleto(id);
        if (p == null || !p.disponible || !p.categoria.negocio.visiblePara(sesionCliente.esProbador())) {
            throw new NotFoundException("Producto no encontrado: " + id);
        }
        return ProductoDto.de(p);
    }
}
