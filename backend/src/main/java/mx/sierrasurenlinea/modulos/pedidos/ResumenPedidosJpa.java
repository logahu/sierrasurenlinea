package mx.sierrasurenlinea.modulos.pedidos;

import mx.sierrasurenlinea.plataforma.ordenes.Pedido;

import jakarta.enterprise.context.ApplicationScoped;
import mx.sierrasurenlinea.plataforma.comun.ResumenPedidos;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

/** Las cifras de pedidos que pide el panel del núcleo. */
@ApplicationScoped
public class ResumenPedidosJpa implements ResumenPedidos {

    @Override
    public long deCliente(Long clienteId) {
        return Pedido.count("cliente.id", clienteId);
    }

    @Override
    public Map<Long, Long> porCliente(Collection<Long> clienteIds) {
        if (clienteIds.isEmpty()) {
            return Map.of();
        }
        return Pedido.getEntityManager()
                .createQuery("select p.cliente.id, count(p) from Pedido p where p.cliente.id in :c group by p.cliente.id",
                        Object[].class)
                .setParameter("c", clienteIds).getResultList().stream()
                .collect(Collectors.toMap(f -> (Long) f[0], f -> (Long) f[1]));
    }

    @Override
    public String subconsultaPorCliente(String alias) {
        return "(select count(p) from Pedido p where p.cliente = " + alias + ")";
    }

    @Override
    public Map<Long, Long> entregasPorRepartidor() {
        return Pedido.getEntityManager()
                .createQuery("select p.repartidor.id, count(p) from Pedido p where p.repartidor is not null"
                        + " and p.estado = :e group by p.repartidor.id", Object[].class)
                .setParameter("e", Pedido.ENTREGADO).getResultList().stream()
                .collect(Collectors.toMap(f -> (Long) f[0], f -> (Long) f[1]));
    }

    @Override
    public Map<String, Long> porColonia() {
        return Pedido.getEntityManager()
                .createQuery("select p.colonia, count(p) from Pedido p where p.colonia is not null group by p.colonia",
                        Object[].class)
                .getResultList().stream()
                .collect(Collectors.toMap(f -> (String) f[0], f -> (Long) f[1], Long::sum));
    }
}
