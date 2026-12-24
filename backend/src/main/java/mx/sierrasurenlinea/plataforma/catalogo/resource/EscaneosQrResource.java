package mx.sierrasurenlinea.plataforma.catalogo.resource;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.catalogo.model.VisitaDia;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;

import java.time.LocalDate;
import java.util.List;

/**
 * Cuántas veces se han escaneado los códigos QR de un negocio. Se cuentan con el contador de visitas
 * (rutas /qr/{negocio}/agendar y /qr/{negocio}/resena).
 */
@Path("/api/admin/qr/{slug}")
@Produces(MediaType.APPLICATION_JSON)
public class EscaneosQrResource {

    @Inject
    SesionActual sesion;

    public record Escaneos(Conteo agendar, Conteo resena) {
    }

    public record Conteo(long hoy, long ultimos30, long total) {
    }

    @GET
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO})
    @Transactional
    public Escaneos escaneos(@PathParam("slug") String slug) {
        Negocio n = sesion.negocioEditable(slug);
        return new Escaneos(conteo("/qr/" + n.slug + "/agendar"), conteo("/qr/" + n.slug + "/resena"));
    }

    private static Conteo conteo(String ruta) {
        LocalDate hoy = VisitaDia.hoy();
        List<VisitaDia> dias = VisitaDia.list("ruta", ruta);
        return new Conteo(dias.stream().filter(d -> d.dia.equals(hoy)).mapToLong(d -> d.total).sum(),
                dias.stream().filter(d -> d.dia.isAfter(hoy.minusDays(30))).mapToLong(d -> d.total).sum(),
                dias.stream().mapToLong(d -> d.total).sum());
    }
}
