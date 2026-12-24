package mx.sierrasurenlinea.plataforma.catalogo.resource;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.panache.common.Sort;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.catalogo.model.Visita;
import mx.sierrasurenlinea.plataforma.catalogo.model.VisitaDia;
import mx.sierrasurenlinea.plataforma.catalogo.model.VisitanteDia;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Contador de visitas por página. El sitio llama POST /api/visitas en cada
 * navegación y muestra el total, camuflado como folio, en el pie de página.
 */
@Path("/api/visitas")
@Produces(MediaType.APPLICATION_JSON)
public class VisitaResource {

    /**
     * Solo se aceptan las formas de ruta que existen en el sitio:
     * "/", "/{negocio}", "/{negocio}/producto/{id}", "/giro/{giro}" y, para los clics en la
     * publicidad, "/anuncio/{id}", y los códigos QR, "/qr/{negocio}/agendar" y "/qr/{negocio}/resena". Así nadie puede llenar la tabla con rutas inventadas.
     */
    static final Pattern RUTA_VALIDA = Pattern.compile(
            "^/(anuncio/\\d{1,9}|qr/[a-z0-9-]{1,60}/(agendar|resena)|giro/[a-z0-9-]{1,40}|[a-z0-9-]{1,60}(/producto/\\d{1,9})?)?$");

    /** Robots que se identifican como tales (buscadores y vistas previas de enlaces): no se cuentan. */
    static final Pattern ROBOT = Pattern.compile(
            "bot\\b|crawl|spider|slurp|facebookexternalhit|headlesschrome|lighthouse", Pattern.CASE_INSENSITIVE);

    /**
     * @param contar     {@code false}: solo consulta el total (la página ya se contó en esta sesión)
     * @param visitantes si es su primera visita del día al sitio o al negocio; las versiones anteriores
     *                   del sitio no lo mandan
     */
    public record VisitaRequest(String ruta, Boolean contar, List<VisitanteRequest> visitantes) {}

    /**
     * @param ambito    "/" (todo el sitio) o el slug del negocio de la ruta
     * @param diasDesde días desde su visita anterior, de 1 a 90 (90 = primera vez, o más)
     */
    public record VisitanteRequest(String ambito, Integer diasDesde, String origen) {}

    public record VisitaDto(String ruta, long total) {}

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public VisitaDto registrar(VisitaRequest req, @HeaderParam("User-Agent") String navegador) {
        String ruta = req == null ? null : req.ruta();
        if (ruta == null || !RUTA_VALIDA.matcher(ruta).matches()) {
            throw new BadRequestException("Ruta no válida");
        }
        if (navegador == null || !ROBOT.matcher(navegador).find()) {
            if (req.contar() == null || req.contar()) {
                sumar(ruta);
            }
            contarVisitantes(ruta, req.visitantes());
        }
        Visita v = QuarkusTransaction.requiringNew().call(() -> Visita.<Visita>findById(ruta));
        return new VisitaDto(ruta, v == null ? 0 : v.total);
    }

    /** Totales de todas las páginas, de la más visitada a la menos. Solo el dueño, desde el panel. */
    @GET
    @RolesAllowed(Rol.DUENO)
    public List<VisitaDto> listar() {
        return Visita.<Visita>listAll(Sort.descending("total")).stream()
                .map(v -> new VisitaDto(v.ruta, v.total))
                .toList();
    }

    /** Cuenta al visitante en el sitio y en el negocio de la ruta. Lo que no sea válido se ignora. */
    private static void contarVisitantes(String ruta, List<VisitanteRequest> visitantes) {
        if (visitantes == null) {
            return;
        }
        String negocio = ruta.split("/", 3)[1];
        LocalDate hoy = VisitaDia.hoy();
        for (String ambito : List.of(VisitanteDia.SITIO, negocio)) {
            visitantes.stream()
                    .filter(Objects::nonNull)
                    .filter(v -> ambito.equals(v.ambito()) && valido(v))
                    .findFirst()
                    .ifPresent(v -> sumarVisitante(ambito, hoy, v.diasDesde(), v.origen()));
        }
    }

    private static boolean valido(VisitanteRequest v) {
        return v.diasDesde() != null && v.diasDesde() >= 1 && v.diasDesde() <= VisitanteDia.TOPE_DIAS
                && v.origen() != null && VisitanteDia.ORIGENES.contains(v.origen())
                && (VisitanteDia.SITIO.equals(v.ambito())
                || QuarkusTransaction.requiringNew().call(() -> Negocio.porSlug(v.ambito()).isPresent()));
    }

    private static void sumarVisitante(String ambito, LocalDate dia, int diasDesde, String origen) {
        if (QuarkusTransaction.requiringNew().call(() -> VisitanteDia.sumar(ambito, dia, diasDesde, origen)) > 0) {
            return;
        }
        try {
            QuarkusTransaction.requiringNew().run(() -> VisitanteDia.nuevo(ambito, dia, diasDesde, origen).persist());
        } catch (RuntimeException e) {
            // Otra visita simultánea ya creó el renglón.
            QuarkusTransaction.requiringNew().run(() -> VisitanteDia.sumar(ambito, dia, diasDesde, origen));
        }
    }

    /** Igual, pero en el renglón del día (para el tablero). */
    private static void sumarDia(String ruta) {
        LocalDate hoy = VisitaDia.hoy();
        if (QuarkusTransaction.requiringNew().call(() -> VisitaDia.sumar(ruta, hoy)) > 0) {
            return;
        }
        try {
            QuarkusTransaction.requiringNew().run(() -> VisitaDia.nueva(ruta, hoy).persist());
        } catch (RuntimeException e) {
            QuarkusTransaction.requiringNew().run(() -> VisitaDia.sumar(ruta, hoy));
        }
    }

    /**
     * Suma 1 de forma atómica. La primera visita de una página crea su fila; si dos
     * visitas llegan a la vez y ambas intentan crearla, la que pierde suma sobre la fila
     * que ya existe.
     */
    private static void sumar(String ruta) {
        sumarDia(ruta);
        if (QuarkusTransaction.requiringNew().call(() -> Visita.sumar(ruta)) > 0) {
            return;
        }
        try {
            QuarkusTransaction.requiringNew().run(() -> Visita.nueva(ruta).persist());
        } catch (RuntimeException e) {
            // Llave duplicada: otra visita simultánea ya creó la fila (llega como
            // PersistenceException o QuarkusTransactionException según el momento).
            QuarkusTransaction.requiringNew().run(() -> Visita.sumar(ruta));
        }
    }
}
