package mx.sierrasurenlinea.plataforma.comun;

import io.quarkus.arc.DefaultBean;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Collection;
import java.util.Map;

/** {@link ResumenPedidos} cuando no hay módulo de pedidos: todo en cero. */
@DefaultBean
@ApplicationScoped
public class SinPedidos implements ResumenPedidos {

    @Override
    public long deCliente(Long clienteId) {
        return 0;
    }

    @Override
    public Map<Long, Long> porCliente(Collection<Long> clienteIds) {
        return Map.of();
    }

    @Override
    public String subconsultaPorCliente(String alias) {
        return "0";
    }

    @Override
    public Map<Long, Long> entregasPorRepartidor() {
        return Map.of();
    }

    @Override
    public Map<String, Long> porColonia() {
        return Map.of();
    }
}
