package mx.sierrasurenlinea.modulos.pedidos;

import mx.sierrasurenlinea.plataforma.ordenes.Pedido;
import mx.sierrasurenlinea.plataforma.ordenes.PedidoLinea;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.clientes.DatosDeCliente;
import mx.sierrasurenlinea.plataforma.comun.Errores;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Los pedidos del cliente en «Mis datos»; al borrar su cuenta se conservan como registro de las
 * operaciones de cada negocio, pero sin nombre, teléfono, dirección, ubicación ni notas.
 */
@ApplicationScoped
public class DatosPedidosCliente implements DatosDeCliente {

    public record LineaExportada(String nombre, int cantidad, BigDecimal precioUnitario, String persona,
                                 String detalle, String nota) {
    }

    public record PedidoExportado(String folio, String negocio, String tipo, String modo, String estado,
                                  String nombre, String telefono, String entregar, String colonia, String cuando,
                                  String notas, BigDecimal totalEstimado, BigDecimal lat, BigDecimal lng,
                                  Instant creado, List<LineaExportada> lineas) {
    }

    @Override
    public String clave() {
        return "pedidos";
    }

    @Override
    public int orden() {
        return 20;
    }

    @Override
    public List<PedidoExportado> exportar(Cliente c) {
        List<Pedido> pedidos = Pedido.<Pedido>find(
                "select p from Pedido p join fetch p.negocio where p.cliente = ?1 order by p.creado desc", c).list();
        Map<Long, List<LineaExportada>> lineas = pedidos.isEmpty() ? Map.of()
                : PedidoLinea.<PedidoLinea>list("pedido in ?1 order by orden", pedidos).stream()
                        .collect(Collectors.groupingBy(l -> l.pedido.id, Collectors.mapping(
                                l -> new LineaExportada(l.nombre, l.cantidad, l.precioUnitario, l.persona, l.detalle, l.nota),
                                Collectors.toList())));
        return pedidos.stream().map(p -> new PedidoExportado(p.folio, p.negocio.nombre, p.tipo,
                p.modo, p.estado, p.clienteNombre, p.clienteTelefono, p.entregar, p.colonia, p.cuando, p.notas,
                p.totalEstimado, p.lat, p.lng, p.creado, lineas.getOrDefault(p.id, List.of()))).toList();
    }

    @Override
    public void antesDeBorrar(Cliente c) {
        long enCurso = Pedido.count("cliente = ?1 and estado in ?2", c,
                List.of(Pedido.POR_PAGAR, Pedido.NUEVO, Pedido.ACEPTADO, Pedido.EN_CAMINO));
        if (enCurso > 0) {
            throw Errores.de(Status.CONFLICT, "Tienes pedidos en curso. Cuando terminen podrás borrar tu cuenta.");
        }
    }

    @Override
    public void anonimizar(Cliente c) {
        var em = Pedido.getEntityManager();
        em.createQuery("update PedidoLinea l set l.persona = null, l.nota = null"
                        + " where l.pedido in (select p from Pedido p where p.cliente = :c)")
                .setParameter("c", c).executeUpdate();
        em.createQuery("update Pedido p set p.clienteNombre = :n, p.clienteTelefono = '-', p.entregar = '-',"
                        + " p.notas = null, p.lat = null, p.lng = null, p.mensaje = :m where p.cliente = :c")
                .setParameter("n", ELIMINADO)
                .setParameter("m", "Datos personales eliminados a petición del cliente.")
                .setParameter("c", c).executeUpdate();
    }
}
