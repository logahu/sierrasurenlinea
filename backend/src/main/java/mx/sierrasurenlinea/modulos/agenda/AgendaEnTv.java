package mx.sierrasurenlinea.modulos.agenda;

import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.CitaDto;
import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;
import mx.sierrasurenlinea.plataforma.pantallas.Pantallas;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Las citas de hoy para la TV del negocio, con el enlace de {@link Pantallas} (sin sesión y de solo
 * lectura). La ve quien esté en el local: van sin teléfono, notas, folio ni apellido completo.
 */
@Path("/api/pantalla/agenda/{token}")
@Produces(MediaType.APPLICATION_JSON)
public class AgendaEnTv {

    @Inject
    Pantallas pantallas;

    /** {@code horario}: a qué hora abre y cierra hoy; null = hoy no hay citas. */
    public record AgendaTv(String negocio, String color, LocalDateTime ahora, List<String> horario, List<PersonaTv> personas) {
    }

    public record PersonaTv(String nombre, List<CitaTv> citas) {
    }

    /** {@code confirmada}: el negocio ya la aceptó o la atendió. */
    public record CitaTv(LocalDateTime inicio, LocalDateTime fin, String cliente, String servicio, boolean confirmada,
                         boolean atendida) {
    }

    @GET
    @PermitAll
    @Transactional
    public AgendaTv hoy(@PathParam("token") String token) {
        Negocio n = pantallas.abrir(token, Modulo.AGENDA);
        LocalDateTime ahora = Agenda.ahora();
        LocalDateTime dia = ahora.toLocalDate().atStartOfDay();
        List<Pedido> pedidos = Pedido.<Pedido>find("select p from Pedido p left join fetch p.empleado where p.negocio = ?1"
                + " and p.citaInicio >= ?2 and p.citaInicio < ?3 and p.estado <> 'CANCELADO'"
                + " order by p.citaInicio", n, dia, dia.plusDays(1)).list().stream().filter(p -> Pantallas.seMuestra(n, p.prueba)).toList();
        List<CitaDto> citas = PanelAgenda.citasDto(pedidos, List.of());
        List<Usuario> atienden = Usuario.profesionalesDe(n);
        List<PersonaTv> personas = new ArrayList<>(atienden.stream()
                .map(u -> new PersonaTv(u.nombre, citas.stream().filter(c -> u.id.equals(c.empleadoId())).map(AgendaEnTv::cita).toList()))
                .toList());
        // Citas de alguien que ya no atiende (o sin persona): que no se pierdan de vista.
        List<CitaTv> otras = citas.stream().filter(c -> atienden.stream().noneMatch(u -> u.id.equals(c.empleadoId())))
                .map(AgendaEnTv::cita).toList();
        if (!otras.isEmpty()) {
            personas.add(new PersonaTv("Por asignar", otras));
        }
        return new AgendaTv(n.nombre, n.colorPrimario, ahora,
                AgendaConfig.de(n).horario().comoMapa().get(ahora.getDayOfWeek().getValue()), personas);
    }

    private static CitaTv cita(CitaDto c) {
        return new CitaTv(c.inicio(), c.fin(), Pantallas.nombreCorto(c.clienteNombre()), String.join(" + ", c.servicios()),
                !Pedido.NUEVO.equals(c.estado()), Pedido.ENTREGADO.equals(c.estado()));
    }
}
