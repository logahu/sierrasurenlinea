package mx.sierrasurenlinea.plataforma.tema;

import java.util.List;

/**
 * Los temas que el sitio sabe pintar: cada uno tiene su diseño en el frontend
 * (src/temporadas/_slug.scss y src/paletas/_slug.scss). Un tema nuevo se agrega aquí y allá
 * en el mismo cambio; desde el panel solo se elige entre estos.
 */
public final class TemasDisponibles {

    public record Paleta(String slug, String nombre, String descripcion, List<String> muestra) {
    }

    public static final List<String> TEMPORADAS = List.of("navidad", "reyes");

    /** muestra: los colores principal, acento y fondo, para el panel. */
    public static final List<Paleta> PALETAS = List.of(
            new Paleta("cempasuchil", "Cempasúchil", "Naranja y oro de la flor de Muertos", List.of("#c2410c", "#f59f00", "#fdf6ec")),
            new Paleta("anil", "Añil", "El azul de los textiles teñidos a mano", List.of("#2c4fa3", "#e0a526", "#f6f7fb")),
            new Paleta("mezcal", "Mezcal", "Verde agave y ámbar del mezcal reposado", List.of("#4f7a3a", "#b3591d", "#f8f6ef")),
            new Paleta("barro", "Barro", "Terracota y barro negro de Coyotepec", List.of("#a4432a", "#c9891c", "#f6f1ec")));

    private TemasDisponibles() {
    }

    public static boolean esPaleta(String slug) {
        return PALETAS.stream().anyMatch(p -> p.slug().equals(slug));
    }
}
