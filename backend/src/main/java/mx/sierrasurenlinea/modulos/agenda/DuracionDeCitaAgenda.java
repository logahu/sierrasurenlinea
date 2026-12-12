package mx.sierrasurenlinea.modulos.agenda;

import jakarta.enterprise.context.ApplicationScoped;
import mx.sierrasurenlinea.plataforma.catalogo.DuracionDeCita;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;

/** Lo que dura un bloque de cita, según la configuración de la agenda del negocio. */
@ApplicationScoped
public class DuracionDeCitaAgenda implements DuracionDeCita {

    @Override
    public int minutos(Negocio n) {
        return AgendaConfig.de(n).minutosCita;
    }
}
