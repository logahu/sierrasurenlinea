package mx.sierrasurenlinea.plataforma.catalogo;

import io.quarkus.arc.DefaultBean;
import jakarta.enterprise.context.ApplicationScoped;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;

/** {@link DuracionDeCita} cuando no hay módulo de agenda. */
@DefaultBean
@ApplicationScoped
public class SinDuracionDeCita implements DuracionDeCita {

    @Override
    public int minutos(Negocio n) {
        return MINUTOS;
    }
}
