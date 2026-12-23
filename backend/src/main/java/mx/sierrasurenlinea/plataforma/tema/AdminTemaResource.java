package mx.sierrasurenlinea.plataforma.tema;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.comun.Hora;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * «Tema del sitio» en el panel: modo (automático, una temporada fija, una paleta o normal) y el
 * calendario de las temporadas. Solo el dueño. Los diseños viven en el frontend: aquí se elige.
 */
@Path("/api/admin/tema")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed(Rol.DUENO)
public class AdminTemaResource {

    private static final Set<String> MODOS = Set.of(TemaSitio.AUTOMATICO, TemaSitio.FIJO, TemaSitio.PALETA, TemaSitio.NORMAL);

    @Inject
    SesionActual sesion;

    public record TemporadaAdmin(String slug, String nombre, int inicioMes, int inicioDia, int finMes, int finDia,
            String saludo, boolean activa) {
    }

    /** hoy: lo que el sitio está mostrando ahora mismo, para confirmarlo en el panel. */
    public record Panel(String modo, String tema, List<TemporadaAdmin> temporadas, List<TemasDisponibles.Paleta> paletas,
            TemaResource.TemaHoy hoy) {
    }

    public record Modo(@NotBlank(message = "Elige cómo se escoge el tema.") String modo, String tema) {
    }

    public record Fechas(
            @Min(value = 1, message = "Mes de inicio inválido.") @Max(value = 12, message = "Mes de inicio inválido.") int inicioMes,
            @Min(value = 1, message = "Día de inicio inválido.") @Max(value = 31, message = "Día de inicio inválido.") int inicioDia,
            @Min(value = 1, message = "Mes de fin inválido.") @Max(value = 12, message = "Mes de fin inválido.") int finMes,
            @Min(value = 1, message = "Día de fin inválido.") @Max(value = 31, message = "Día de fin inválido.") int finDia,
            @NotBlank(message = "Escribe el saludo.") @Size(max = 160, message = "El saludo es muy largo (máx. 160).") String saludo,
            boolean activa) {
    }

    @GET
    @Transactional
    public Panel ver() {
        TemaSitio t = TemaSitio.actual();
        List<TemporadaAdmin> temporadas = TemporadaSitio.enOrden().stream()
                .filter(s -> TemasDisponibles.TEMPORADAS.contains(s.slug)).map(AdminTemaResource::dto).toList();
        return new Panel(t.modo, t.tema, temporadas, TemasDisponibles.PALETAS, TemaResource.calcular(t, Hora.hoy()));
    }

    @PUT
    @Transactional
    public Panel cambiarModo(@Valid @NotNull Modo m) {
        if (!MODOS.contains(m.modo())) {
            throw Errores.de(Status.BAD_REQUEST, "Ese modo no existe.");
        }
        String tema = null;
        if (TemaSitio.FIJO.equals(m.modo())) {
            if (m.tema() == null || TemporadaSitio.porSlug(m.tema()).isEmpty() || !TemasDisponibles.TEMPORADAS.contains(m.tema())) {
                throw Errores.de(Status.BAD_REQUEST, "Elige la temporada que quieres dejar puesta.");
            }
            tema = m.tema();
        } else if (TemaSitio.PALETA.equals(m.modo())) {
            if (!TemasDisponibles.esPaleta(m.tema())) {
                throw Errores.de(Status.BAD_REQUEST, "Elige una de las paletas.");
            }
            tema = m.tema();
        }
        TemaSitio t = TemaSitio.actual();
        t.modo = m.modo();
        t.tema = tema;
        Bitacora.anotar(sesion.usuario(), null, Bitacora.TEMA, null, "Cambió el tema del sitio", descripcion(t));
        return ver();
    }

    @PUT
    @Path("/temporadas/{slug}")
    @Transactional
    public TemporadaAdmin editarTemporada(@PathParam("slug") String slug, @Valid @NotNull Fechas f) {
        TemporadaSitio s = TemporadaSitio.porSlug(slug)
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "Esa temporada no existe."));
        exigirFecha(f.inicioMes(), f.inicioDia(), "inicio");
        exigirFecha(f.finMes(), f.finDia(), "fin");
        s.inicioMes = f.inicioMes();
        s.inicioDia = f.inicioDia();
        s.finMes = f.finMes();
        s.finDia = f.finDia();
        s.saludo = f.saludo().trim().replaceAll("\\s+", " ");
        s.activa = f.activa();
        Bitacora.anotar(sesion.usuario(), null, Bitacora.TEMA, s.id, "Editó la temporada «" + s.nombre + "»",
                String.format("del %d/%d al %d/%d%s", s.inicioDia, s.inicioMes, s.finDia, s.finMes, s.activa ? "" : " (apagada)"));
        return dto(s);
    }

    /** 29 de febrero se permite (cuenta en los años bisiestos). */
    private static void exigirFecha(int mes, int dia, String cual) {
        try {
            LocalDate.of(2024, mes, dia);
        } catch (DateTimeException e) {
            throw Errores.de(Status.BAD_REQUEST, "La fecha de " + cual + " no existe (" + dia + "/" + mes + ").");
        }
    }

    private static String descripcion(TemaSitio t) {
        return switch (t.modo) {
            case TemaSitio.FIJO -> "Temporada fija: " + t.tema;
            case TemaSitio.PALETA -> "Paleta: " + t.tema;
            case TemaSitio.NORMAL -> "Normal, sin temporada";
            default -> "Automático por calendario";
        };
    }

    private static TemporadaAdmin dto(TemporadaSitio s) {
        return new TemporadaAdmin(s.slug, s.nombre, s.inicioMes, s.inicioDia, s.finMes, s.finDia, s.saludo, s.activa);
    }
}
