package mx.sierrasurenlinea.plataforma.comun;

import java.util.Collection;
import java.util.Map;

/**
 * Cifras de pedidos que muestra el panel del núcleo (clientes, equipo, colonias) sin depender
 * del módulo de pedidos: el módulo la implementa. Si el módulo no está, {@link SinPedidos}
 * responde ceros.
 */
public interface ResumenPedidos {

    /** Número de pedidos de un cliente. */
    long deCliente(Long clienteId);

    /** Número de pedidos por id de cliente (los que no tienen pedidos no aparecen). */
    Map<Long, Long> porCliente(Collection<Long> clienteIds);

    /**
     * Subconsulta JPQL con el número de pedidos del cliente cuyo alias en la consulta es
     * {@code alias}, para filtrar u ordenar listas de clientes, p. ej.
     * {@code "(select count(p) from Pedido p where p.cliente = c)"}.
     */
    String subconsultaPorCliente(String alias);

    /** Pedidos entregados por id del repartidor (usuario del equipo). */
    Map<Long, Long> entregasPorRepartidor();

    /** Número de pedidos por nombre de colonia, tal como se guardó en el pedido. */
    Map<String, Long> porColonia();
}
