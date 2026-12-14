package mx.sierrasurenlinea.modulos.agenda;

import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.SesionCliente;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

/** Horarios libres de un negocio con agenda, para que el cliente aparte su cita. */
@Path("/api/negocios/{slug}/agenda")
@Produces(MediaType.APPLICATION_JSON)
public class AgendaResource {

    @Inject
    SesionCliente sesionCliente;

    /** Quien atiende, sin datos privados (ni teléfono ni correo). */
    public record Profesional(Long id, String nombre, String especialidades, String avatar) {
    }

    public record Disponibilidad(int minutosCita, int duracionMinutos, List<Profesional> profesionales,
                                 Map<Integer, List<String>> horario, List<Agenda.Dia> dias) {
    }

    /**
     * @param servicios cuántos bloques ocupa la cita (la suma de los de cada servicio; hasta 6 h)
     * @param empleado  solo esa persona; vacío = cualquiera
     */
    @GET
    @Transactional
    public Disponibilidad disponibilidad(@PathParam("slug") String slug,
                                         @QueryParam("desde") String desde,
                                         @QueryParam("dias") @DefaultValue("7") int dias,
                                         @QueryParam("servicios") @DefaultValue("1") int servicios,
                                         @QueryParam("empleado") Long empleado) {
        Negocio n = Negocio.visiblePorSlug(slug, sesionCliente.esProbador())
                .filter(x -> x.tieneModulo(Modulo.AGENDA))
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "Este negocio no tiene agenda en línea."));
        LocalDate inicio;
        try {
            inicio = desde == null || desde.isBlank() ? Agenda.ahora().toLocalDate() : LocalDate.parse(desde);
        } catch (DateTimeParseException e) {
            throw Errores.de(Status.BAD_REQUEST, "Fecha no válida.");
        }
        AgendaConfig cfg = AgendaConfig.de(n);
        int bloques = Math.max(1, Math.min(servicios, Agenda.maxBloques(cfg.minutosCita)));
        List<Profesional> profesionales = Usuario.profesionalesDe(n).stream()
                .map(u -> new Profesional(u.id, u.nombre, u.especialidades, u.avatar)).toList();
        return new Disponibilidad(cfg.minutosCita, cfg.minutosCita * bloques, profesionales,
                cfg.horario().comoMapa(), Agenda.disponibilidad(n, inicio, dias, bloques, empleado));
    }
}
