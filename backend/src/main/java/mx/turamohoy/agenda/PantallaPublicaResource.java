package mx.turamohoy.agenda;

import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import mx.turamohoy.admin.Errores;
import mx.turamohoy.admin.Rol;
import mx.turamohoy.admin.SesionActual;
import mx.turamohoy.catalogo.model.Negocio;
import mx.turamohoy.historial.Bitacora;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

/**
 * La agenda que ve la TV con su token (pública, solo lectura). Va en su propia clase porque
 * AdminAgendaResource ya ocupa /api/admin/agenda y JAX-RS elige la clase antes que el método.
 */
@Path("/api/pantalla")
@Produces(MediaType.APPLICATION_JSON)
public class PantallaPublicaResource {

    /** La agenda en solo lectura para la TV: sin teléfonos, notas, folios ni apellidos. */
    @GET
    @Path("/{token}")
    @PermitAll
    @Transactional
    public AdminAgendaResource.AgendaDto agenda(@PathParam("token") String token, @QueryParam("desde") String desde,
                                                @QueryParam("dias") @DefaultValue("1") int dias) {
        PantallaAgenda p = token == null || token.length() < 20 || token.length() > 100 ? null
                : PantallaAgenda.<PantallaAgenda>find("tokenHash", PantallasResource.hash(token)).firstResult();
        if (p == null || p.revocada != null || !p.negocio.agendaActiva) {
            throw Errores.de(Status.GONE, "Esta pantalla ya no está activa. Pide un enlace nuevo en el panel (Agenda → Pantallas).");
        }
        LocalDate hoy = Agenda.ahora().toLocalDate();
        LocalDate inicio;
        try {
            inicio = desde == null || desde.isBlank() ? hoy : LocalDate.parse(desde);
        } catch (DateTimeParseException e) {
            throw Errores.de(Status.BAD_REQUEST, "Fecha no válida.");
        }
        if (inicio.isBefore(hoy.minusDays(PantallasResource.DIAS_ATRAS)) || inicio.isAfter(hoy.plusDays(PantallasResource.DIAS_ADELANTE))) {
            throw Errores.de(Status.BAD_REQUEST, "La pantalla solo muestra de una semana atrás a dos meses adelante.");
        }
        Instant ahora = Instant.now();
        if (p.ultimoUso == null || p.ultimoUso.isBefore(ahora.minus(Duration.ofMinutes(10)))) {
            p.ultimoUso = ahora;
        }
        AdminAgendaResource.AgendaDto a = AdminAgendaResource.armar(p.negocio, inicio, dias == 7 ? 7 : 1, null);
        return new AdminAgendaResource.AgendaDto(a.negocioSlug(), a.negocioNombre(), false, a.profesionales(),
                a.citas().stream().map(c -> new AdminAgendaResource.CitaDto(c.pedidoId(), null, c.estado(), c.inicio(), c.fin(),
                        c.empleadoId(), c.empleadoNombre(), PantallasResource.nombreCorto(c.clienteNombre()), null, c.servicios(), null,
                        c.prueba(), c.categoria(), c.sinServicio())).toList(),
                a.categorias(), a.horario(), a.minutosCita(),
                a.bloqueos().stream().map(b -> new AdminAgendaResource.BloqueoDto(b.id(), b.inicio(), b.fin(), b.empleadoId(),
                        b.empleadoNombre(), null, 0)).toList());
    }
}
