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
 * Pantallas de agenda: el encargado (o el dueño) crea un enlace para dejar la agenda abierta en una TV.
 * El enlace no es la sesión de nadie: solo lee la agenda de ese negocio, sin teléfonos, notas ni apellidos,
 * y se puede revocar en cualquier momento.
 */
@Path("/api/admin/agenda/negocios/{slug}/pantallas")
@Produces(MediaType.APPLICATION_JSON)
public class PantallasResource {

    static final int MAXIMO_ACTIVAS = 5;
    /** La pantalla puede ver de 7 días atrás a 60 días adelante. */
    static final int DIAS_ATRAS = 7;
    static final int DIAS_ADELANTE = 60;
    private static final SecureRandom AZAR = new SecureRandom();

    @Inject
    SesionActual sesion;

    @ConfigProperty(name = "sierrasur.sitio.url", defaultValue = "https://sierrasurenlinea.com.mx")
    String sitio;

    public record Pantalla(Long id, String nombre, Instant creado, Instant ultimoUso) {
    }

    /** Respuesta al crear: la única vez que se ve la URL (el token no se guarda). */
    public record PantallaNueva(Long id, String nombre, String url) {
    }

    public record NuevaPantalla(@NotBlank(message = "Ponle un nombre, por ejemplo «TV de recepción».")
                                @Size(max = 60) String nombre) {
    }

    // ------------------------------------------------------------------ panel

    @GET
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO})
    @Transactional
    public List<Pantalla> pantallas(@PathParam("slug") String slug) {
        Negocio n = sesion.negocioEditable(slug);
        return PantallaAgenda.<PantallaAgenda>list("negocio = ?1 and revocada is null order by creado", n).stream()
                .map(p -> new Pantalla(p.id, p.nombre, p.creado, p.ultimoUso)).toList();
    }

    @POST
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO})
    @Transactional
    public Response crear(@PathParam("slug") String slug, @Valid @NotNull NuevaPantalla nueva) {
        Negocio n = sesion.negocioEditable(slug);
        if (!n.agendaActiva) {
            throw Errores.de(Status.CONFLICT, "Primero activa la agenda en línea de " + n.nombre + ".");
        }
        if (PantallaAgenda.count("negocio = ?1 and revocada is null", n) >= MAXIMO_ACTIVAS) {
            throw Errores.de(Status.CONFLICT, "Ya hay " + MAXIMO_ACTIVAS + " pantallas activas. Desactiva una que ya no uses.");
        }
        byte[] bytes = new byte[32];
        AZAR.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        PantallaAgenda p = new PantallaAgenda();
        p.negocio = n;
        p.nombre = nueva.nombre().trim();
        p.tokenHash = hash(token);
        p.creado = Instant.now();
        p.creadoPor = sesion.usuario();
        p.persist();
        Bitacora.anotar(sesion.usuario(), n, Bitacora.NEGOCIO, n.id, "Creó la pantalla de agenda «" + p.nombre + "»", null);
        return Response.status(Status.CREATED)
                .entity(new PantallaNueva(p.id, p.nombre, sitio.replaceAll("/+$", "") + "/pantalla/" + token)).build();
    }

    @DELETE
    @Path("/{id}")
    @RolesAllowed({Rol.DUENO, Rol.ENCARGADO})
    @Transactional
    public void revocar(@PathParam("slug") String slug, @PathParam("id") Long id) {
        Negocio n = sesion.negocioEditable(slug);
        PantallaAgenda p = PantallaAgenda.<PantallaAgenda>find("id = ?1 and negocio = ?2", id, n).firstResult();
        if (p == null || p.revocada != null) {
            throw Errores.de(Status.NOT_FOUND, "Esa pantalla ya no está activa.");
        }
        p.revocada = Instant.now();
        Bitacora.anotar(sesion.usuario(), n, Bitacora.NEGOCIO, n.id, "Desactivó la pantalla de agenda «" + p.nombre + "»", null);
    }

    /** «Josefina Reyes López» → «Josefina R.» (la TV la pueden ver los clientes del salón). */
    static String nombreCorto(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            return "Cliente";
        }
        String[] p = nombre.trim().split("\\s+");
        return p.length == 1 ? p[0] : p[0] + " " + p[1].charAt(0) + ".";
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
