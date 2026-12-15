package mx.sierrasurenlinea.plataforma.catalogo;

import jakarta.enterprise.context.ApplicationScoped;
import mx.sierrasurenlinea.plataforma.fotos.UsosDeFoto;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.catalogo.model.Platillo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Producto;
import mx.sierrasurenlinea.plataforma.catalogo.model.Restaurante;

import java.util.ArrayList;
import java.util.List;

/** Usos de una foto en el catálogo: productos, portada, lugares de comida y platillos. */
@ApplicationScoped
public class UsosEnCatalogo implements UsosDeFoto {

    @Override
    public List<String> usos(String url) {
        List<String> usos = new ArrayList<>();
        Producto.<Producto>list("imagenUrl = ?1 or galeria like ?2", url, "%" + url + "%")
                .forEach(p -> usos.add("Producto: " + p.nombre));
        if (Negocio.count("portadaUrl", url) > 0) {
            usos.add("Portada del negocio");
        }
        if (Negocio.count("galeria like ?1", "%" + url + "%") > 0) {
            usos.add("Carrusel del negocio");
        }
        Restaurante.<Restaurante>list("imagenUrl", url).forEach(r -> usos.add("Lugar de comida: " + r.nombre));
        Platillo.<Platillo>list("imagenUrl", url).forEach(p -> usos.add("Platillo: " + p.nombre));
        return usos;
    }

    @Override
    public int orden() {
        return 0;
    }
}
