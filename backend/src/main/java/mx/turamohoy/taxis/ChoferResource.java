package mx.turamohoy.taxis;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import mx.turamohoy.admin.Rol;
import mx.turamohoy.admin.SesionActual;
import mx.turamohoy.admin.Usuario;
import mx.turamohoy.agenda.Agenda;
import mx.turamohoy.catalogo.model.Negocio;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Lo que ve el chofer al entrar: su sitio, el turno, la unidad que maneja hoy y su estado del día.
 * Desde aquí sale a comer, pide permiso, reactiva su servicio o termina su turno.
 */
@Path("/api/chofer")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed(Rol.CHOFER)
public class ChoferResource {

    @Inject
    SesionActual sesion;

    public record MiTurno(String sitio, String sitioSlug, String color, String turnoInicio, String turnoFin,
                          boolean enTurno, LocalDate hoy, TaxiPanelResource.UnidadDto unidad, boolean esTitular,
                          String asignadoPor, String licencia, LocalDate licenciaVence, boolean licenciaVencida,
                          String nombre, String avatar, Asistencia.EstadoDia dia, List<String> acciones,
                          int minutosComida) {
    }

    @GET
    @Path("/hoy")
    @Transactional
    public MiTurno hoy() {
        return miTurno(sesion.usuario());
    }

    /** El chofer registra su comida, un permiso (con motivo), su regreso o el fin de su turno. */
    @POST
    @Path("/estado")
    @Transactional
    public MiTurno estado(@Valid @NotNull TaxiPanelResource.MovimientoNuevo m) {
        Usuario u = sesion.usuario();
        ChoferDia dia = delDia(u);
        Asistencia.registrar(u.negocio, TaxiSitio.de(u.negocio), u, dia == null ? null : dia.unidad,
                m.tipo().trim().toUpperCase(), m.motivo(), u, false);
        return miTurno(u);
    }

    private static ChoferDia delDia(Usuario u) {
        return ChoferDia.<ChoferDia>find("chofer = ?1 and llave.fecha = ?2", u, TaxiPanelResource.hoy())
                .firstResultOptional().orElse(null);
    }

    private static MiTurno miTurno(Usuario u) {
        Negocio n = u.negocio;
        TaxiSitio t = TaxiSitio.de(n);
        LocalDate hoy = TaxiPanelResource.hoy();
        LocalTime ahora = LocalTime.now(Agenda.ZONA);
        ChoferDia dia = delDia(u);
        TaxiChofer f = TaxiChofer.<TaxiChofer>findByIdOptional(u.id).orElse(null);
        LocalDate vence = f == null ? null : f.licenciaVence;
        Asistencia.EstadoDia estado = Asistencia.estado(Asistencia.delDia(u, hoy), Instant.now());
        return new MiTurno(n.nombre, n.slug, n.colorPrimario, t.turnoInicio.toString(), t.turnoFin.toString(),
                !ahora.isBefore(t.turnoInicio) && ahora.isBefore(t.turnoFin), hoy,
                dia == null ? null : TaxiPanelResource.UnidadDto.de(dia.unidad),
                dia != null && dia.unidad.titular != null && dia.unidad.titular.id.equals(u.id),
                dia == null || dia.asignadoPor == null ? null : dia.asignadoPor.nombre,
                f == null ? null : f.licencia, vence, vence != null && vence.isBefore(hoy),
                u.nombre, u.avatar, estado, Asistencia.permitidos(estado, false), Asistencia.MINUTOS_COMIDA);
    }
}
