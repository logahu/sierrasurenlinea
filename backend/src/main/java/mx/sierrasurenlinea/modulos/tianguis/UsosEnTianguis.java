package mx.sierrasurenlinea.modulos.tianguis;

import jakarta.enterprise.context.ApplicationScoped;
import mx.sierrasurenlinea.plataforma.fotos.UsosDeFoto;

import java.util.List;

/** Una foto usada en un anuncio del Tianguis (las fotos se guardan como lista JSON). */
@ApplicationScoped
public class UsosEnTianguis implements UsosDeFoto {

    @Override
    public List<String> usos(String url) {
        return AnuncioTianguis.<AnuncioTianguis>list("fotos like ?1", "%\"" + url + "\"%").stream()
                .map(a -> "Tianguis: " + a.titulo).toList();
    }

    @Override
    public int orden() {
        return 20;
    }
}
