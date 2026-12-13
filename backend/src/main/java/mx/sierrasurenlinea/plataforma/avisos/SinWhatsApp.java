package mx.sierrasurenlinea.plataforma.avisos;

import io.quarkus.arc.DefaultBean;
import jakarta.enterprise.context.ApplicationScoped;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;

import java.util.List;

/** {@link MensajesPorWhatsApp} cuando no hay módulo de WhatsApp: no envía nada. */
@DefaultBean
@ApplicationScoped
public class SinWhatsApp implements MensajesPorWhatsApp {

    @Override
    public boolean plantilla(Negocio n, String telefono, String plantilla, List<String> parametros, List<String> botones) {
        return false;
    }
}
