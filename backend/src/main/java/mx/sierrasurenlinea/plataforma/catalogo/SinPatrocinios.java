package mx.sierrasurenlinea.plataforma.catalogo;

import io.quarkus.arc.DefaultBean;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Map;

/** {@link Patrocinios} cuando no hay módulo de publicidad. */
@DefaultBean
@ApplicationScoped
public class SinPatrocinios implements Patrocinios {

    @Override
    public Map<Long, Integer> deHoy() {
        return Map.of();
    }
}
