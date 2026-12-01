package mx.turamohoy.taxis;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import mx.turamohoy.admin.Rol;
import mx.turamohoy.admin.SesionActual;
import mx.turamohoy.admin.Usuario;
import mx.turamohoy.agenda.Agenda;
import mx.turamohoy.catalogo.model.Negocio;

import java.time.LocalDate;
import java.time.LocalTime;

/** Lo que ve el chofer al entrar: su sitio, el turno y la unidad que maneja hoy. */
@Path("/api/chofer")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed(Rol.CHOFER)
public class ChoferResource {

    @Inject
    SesionActual sesion;

    public record MiTurno(String sitio, String sitioSlug, String color, String turnoInicio, String turnoFin,
                          boolean enTurno, LocalDate hoy, TaxiPanelResource.UnidadDto unidad, boolean esTitular,
                          String asignadoPor, String licencia, LocalDate licenciaVence, boolean licenciaVencida) {
    }

    @GET
    @Path("/hoy")
    @Transactional
    public MiTurno hoy() {
        Usuario u = sesion.usuario();
        Negocio n = u.negocio;
        TaxiSitio t = TaxiSitio.de(n);
        LocalDate hoy = TaxiPanelResource.hoy();
        LocalTime ahora = LocalTime.now(Agenda.ZONA);
        ChoferDia dia = ChoferDia.<ChoferDia>find("chofer = ?1 and llave.fecha = ?2", u, hoy).firstResultOptional()
                .orElse(null);
        TaxiChofer f = TaxiChofer.<TaxiChofer>findByIdOptional(u.id).orElse(null);
        LocalDate vence = f == null ? null : f.licenciaVence;
        return new MiTurno(n.nombre, n.slug, n.colorPrimario, t.turnoInicio.toString(), t.turnoFin.toString(),
                !ahora.isBefore(t.turnoInicio) && ahora.isBefore(t.turnoFin), hoy,
                dia == null ? null : TaxiPanelResource.UnidadDto.de(dia.unidad),
                dia != null && dia.unidad.titular != null && dia.unidad.titular.id.equals(u.id),
                dia == null || dia.asignadoPor == null ? null : dia.asignadoPor.nombre,
                f == null ? null : f.licencia, vence, vence != null && vence.isBefore(hoy));
    }
}
