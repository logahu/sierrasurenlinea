package mx.sierrasurenlinea.modulos.publicidad;

import jakarta.enterprise.context.ApplicationScoped;
import mx.sierrasurenlinea.plataforma.fotos.UsosDeFoto;

import java.util.List;

/** Una foto usada como imagen de un anuncio (banner). */
@ApplicationScoped
public class UsosEnPublicidad implements UsosDeFoto {

    @Override
    public List<String> usos(String url) {
        return Anuncio.<Anuncio>list("imagenUrl", url).stream().map(a -> "Anuncio: " + a.titulo).toList();
    }

    @Override
    public int orden() {
        return 10;
    }
}
