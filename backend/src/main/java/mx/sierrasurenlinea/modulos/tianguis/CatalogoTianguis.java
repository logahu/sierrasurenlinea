package mx.sierrasurenlinea.modulos.tianguis;

import io.quarkus.hibernate.orm.panache.Panache;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Parameters;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.tianguis.AnuncioTianguis.Estado;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.AnuncioDetalle;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.AnuncioResumen;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.CategoriaDto;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.Pagina;
import mx.sierrasurenlinea.plataforma.comun.Errores;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Lo que ve el público del Tianguis Sierra Sur: categorías con su conteo, búsqueda con filtros y la
 * ficha de cada anuncio. Corre dentro de la transacción de quien llama.
 */
@ApplicationScoped
public class CatalogoTianguis {

    static final int MAX_TAMANO = 24;

    /** Condición JPQL de «visible al público» (alias a). */
    static final String VISIBLE = "((a.estado = :publicado and a.fechaVencimiento > :ahora)"
            + " or (a.estado = :vendido and a.fechaVendido > :hace7)) and a.categoria.activa = true";

    /** Filtros de la búsqueda (todos opcionales menos orden, página y tamaño). */
    public record Filtros(String q, String categoria, String condicion, String tipo, BigDecimal precioMin,
                          BigDecimal precioMax, String orden, int pagina, int tamano) {
    }

    static Parameters visibles(LocalDateTime ahora) {
        return Parameters.with("publicado", Estado.PUBLICADO).and("vendido", Estado.VENDIDO)
                .and("ahora", ahora).and("hace7", ahora.minusDays(Tianguis.DIAS_VENDIDO_VISIBLE));
    }

    /** Categorías activas con cuántos anuncios visibles tiene cada una. */
    public List<CategoriaDto> categorias() {
        LocalDateTime ahora = Tianguis.ahora();
        List<CategoriaTianguis> cats = CategoriaTianguis.list("activa = true order by orden, nombre");
        Map<Long, Long> conteo = new HashMap<>();
        Panache.getEntityManager()
                .createQuery("select a.categoria.id, count(a) from AnuncioTianguis a where " + VISIBLE
                        + " and a.estado = :publicado group by a.categoria.id", Object[].class)
                .setParameter("publicado", Estado.PUBLICADO).setParameter("vendido", Estado.VENDIDO)
                .setParameter("ahora", ahora).setParameter("hace7", ahora.minusDays(Tianguis.DIAS_VENDIDO_VISIBLE))
                .getResultList().forEach(r -> conteo.put((Long) r[0], (Long) r[1]));
        return cats.stream().map(c -> CategoriaDto.de(c, conteo.getOrDefault(c.id, 0L))).toList();
    }

    /**
     * Anuncios visibles con filtros combinables. {@code orden}: recientes, precioAsc o precioDesc; los
     * vendidos van al final. {@code tipo}: ARTICULO o SERVICIO. {@code tamano} máximo {@value #MAX_TAMANO}.
     */
    public Pagina<AnuncioResumen> anuncios(Filtros f) {
        LocalDateTime ahora = Tianguis.ahora();
        StringBuilder w = new StringBuilder("from AnuncioTianguis a where ").append(VISIBLE);
        Parameters p = visibles(ahora);
        String[] palabras = Tianguis.normalizar(f.q()).split(" ");
        for (int i = 0; i < palabras.length && i < 8; i++) {
            if (!palabras[i].isBlank()) {
                w.append(" and a.busqueda like :q").append(i);
                p.and("q" + i, "%" + palabras[i] + "%");
            }
        }
        if (f.categoria() != null && !f.categoria().isBlank()) {
            w.append(" and a.categoria.slug = :categoria");
            p.and("categoria", f.categoria().trim());
        }
        if (f.tipo() != null && !f.tipo().isBlank()) {
            try {
                p.and("tipo", CategoriaTianguis.Tipo.valueOf(f.tipo().trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                throw Errores.de(Status.BAD_REQUEST, "Tipo no válido.");
            }
            w.append(" and a.categoria.tipo = :tipo");
        }
        if (f.condicion() != null && !f.condicion().isBlank()) {
            try {
                p.and("condicion", AnuncioTianguis.Condicion.valueOf(f.condicion().trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                throw Errores.de(Status.BAD_REQUEST, "Condición no válida.");
            }
            w.append(" and a.condicion = :condicion");
        }
        if (f.precioMin() != null) {
            w.append(" and a.precio >= :precioMin");
            p.and("precioMin", f.precioMin());
        }
        if (f.precioMax() != null) {
            w.append(" and a.precio <= :precioMax");
            p.and("precioMax", f.precioMax());
        }
        String porOrden = orden(f.orden());
        int t = tamano(f.tamano());
        int pag = Math.max(0, f.pagina());
        var consulta = AnuncioTianguis.<AnuncioTianguis>find(
                w + " order by case when a.estado = :vendido then 1 else 0 end, " + porOrden + ", a.id desc", p);
        long total = consulta.count();
        List<AnuncioResumen> lista = consulta.page(Page.of(pag, t)).list().stream().map(AnuncioResumen::de).toList();
        return new Pagina<>(lista, total, pag, t, paginas(total, t));
    }

    /** Ficha de un anuncio visible; cuenta la visita. Lo demás (pendiente, pausado…) es 404. */
    public AnuncioDetalle ficha(Long id) {
        AnuncioTianguis a = visible(id);
        a.vistas++;
        return AnuncioDetalle.de(a);
    }

    /** El anuncio si el público lo puede ver; si no, 404. */
    public AnuncioTianguis visible(Long id) {
        return AnuncioTianguis.<AnuncioTianguis>findByIdOptional(id)
                .filter(a -> a.visible(Tianguis.ahora()) && a.categoria.activa)
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "Este anuncio ya no está disponible."));
    }

    // ------------------------------------------------------------------ Reglas (sin base de datos)

    /** El ORDER BY de cada orden. «A cotizar» (sin precio) va después de los que tienen precio. */
    static String orden(String orden) {
        return switch (orden) {
            case "precioAsc" -> "case when a.precio is null then 1 else 0 end, a.precio asc, a.fechaPublicacion desc";
            case "precioDesc" -> "case when a.precio is null then 1 else 0 end, a.precio desc, a.fechaPublicacion desc";
            case "recientes" -> "a.fechaPublicacion desc";
            default -> throw Errores.de(Status.BAD_REQUEST, "Orden no válido.");
        };
    }

    /** Tamaño de página entre 1 y {@value #MAX_TAMANO}. */
    static int tamano(int pedido) {
        return Math.max(1, Math.min(pedido, MAX_TAMANO));
    }

    static int paginas(long total, int tamano) {
        return (int) Math.ceil(total / (double) tamano);
    }
}
