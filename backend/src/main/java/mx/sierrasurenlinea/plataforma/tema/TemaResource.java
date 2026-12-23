package mx.sierrasurenlinea.plataforma.tema;

import jakarta.transaction.Transactional;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import mx.sierrasurenlinea.plataforma.comun.Hora;

import java.time.LocalDate;

/**
 * El tema que el sitio debe mostrar hoy (hora de Miahuatlán). El frontend lo pide al abrir y,
 * si el servidor tarda en despertar, usa mientras tanto su propio calendario.
 */
@Path("/api/sitio/tema")
@Produces(MediaType.APPLICATION_JSON)
public class TemaResource {

    public record TemporadaHoy(String slug, String nombre, String saludo) {
    }

    /** Solo uno de los dos (o ninguno, en modo normal o fuera de temporada). */
    public record TemaHoy(String modo, TemporadaHoy temporada, String paleta) {
    }

    @GET
    @Transactional
    public TemaHoy hoy() {
        return calcular(TemaSitio.actual(), Hora.hoy());
    }

    static TemaHoy calcular(TemaSitio t, LocalDate hoy) {
        return switch (t.modo) {
            case TemaSitio.FIJO -> new TemaHoy(t.modo, TemporadaSitio.porSlug(t.tema).map(TemaResource::dto).orElse(null), null);
            case TemaSitio.PALETA -> new TemaHoy(t.modo, null, TemasDisponibles.esPaleta(t.tema) ? t.tema : null);
            case TemaSitio.NORMAL -> new TemaHoy(t.modo, null, null);
            default -> new TemaHoy(TemaSitio.AUTOMATICO, TemporadaSitio.enOrden().stream()
                    .filter(s -> s.activa && s.incluye(hoy)).findFirst().map(TemaResource::dto).orElse(null), null);
        };
    }

    private static TemporadaHoy dto(TemporadaSitio s) {
        return new TemporadaHoy(s.slug, s.nombre, s.saludo);
    }
}
