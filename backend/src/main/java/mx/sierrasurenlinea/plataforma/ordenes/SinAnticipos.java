package mx.sierrasurenlinea.plataforma.ordenes;

import io.quarkus.arc.DefaultBean;
import jakarta.enterprise.context.ApplicationScoped;

/** {@link Anticipos} cuando no hay módulo de cobros. */
@DefaultBean
@ApplicationScoped
public class SinAnticipos implements Anticipos {

    @Override
    public String crear(Pedido p) {
        return null;
    }
}
