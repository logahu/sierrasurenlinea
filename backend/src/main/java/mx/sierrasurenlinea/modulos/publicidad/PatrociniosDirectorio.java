package mx.sierrasurenlinea.modulos.publicidad;

import jakarta.enterprise.context.ApplicationScoped;
import mx.sierrasurenlinea.plataforma.catalogo.Patrocinios;

import java.util.Map;

/** Los negocios con anuncio vigente en la posición DIRECTORIO van primero, en su orden. */
@ApplicationScoped
public class PatrociniosDirectorio implements Patrocinios {

    @Override
    public Map<Long, Integer> deHoy() {
        return Anuncio.patrocinados(Anuncio.hoy());
    }
}
