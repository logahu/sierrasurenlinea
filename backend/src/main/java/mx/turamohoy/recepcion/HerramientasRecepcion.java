package mx.turamohoy.recepcion;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;
import mx.turamohoy.admin.Errores;
import mx.turamohoy.agenda.Agenda;
import mx.turamohoy.clientes.EnlacesAcceso;
import mx.turamohoy.whatsapp.WaConversacion;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Las herramientas de la recepcionista IA sobre la agenda ({@link CitasRecepcion}). El negocio y el teléfono
 * del cliente salen de {@link ContextoConversacion}, nunca de los argumentos. Siempre devuelven texto: si algo
 * falla, el mensaje de error va al modelo para que lo explique o pruebe otra cosa.
 */
@ApplicationScoped
public class HerramientasRecepcion {

    /** Máximo de horarios que se listan por día (para no saturar el mensaje). */
    static final int MAX_HORAS_POR_DIA = 12;

    @Inject
    CitasRecepcion citas;

    @Inject
    ContextoConversacion contexto;

    @Inject
    EnlacesAcceso enlaces;

    @ConfigProperty(name = "sierrasur.whatsapp.pausa-humano-horas", defaultValue = "12")
    int pausaHumanoHoras;

    @Tool("Lista los servicios que se pueden agendar, con su id, precio y duración.")
    public String servicios() {
        return intentar(d -> {
            List<CitasRecepcion.Servicio> lista = citas.servicios(d.negocioSlug());
            if (lista.isEmpty()) {
                return "Este negocio no tiene servicios disponibles para agendar.";
            }
            return lista.stream()
                    .map(s -> "- id " + s.id() + ": " + s.nombre() + " — " + precio(s.precio(), s.unidadPrecio())
                            + " (" + duracion(s.minutos()) + ")")
                    .collect(Collectors.joining("\n"));
        });
    }

    @Tool("Lista quién atiende (profesionales), con su id y especialidades.")
    public String profesionales() {
        return intentar(d -> {
            List<CitasRecepcion.Profesional> lista = citas.profesionales(d.negocioSlug());
            if (lista.isEmpty()) {
                return "No hay profesionales con agenda en este momento.";
            }
            return lista.stream()
                    .map(p -> "- id " + p.id() + ": " + p.nombre()
                            + (p.especialidades() == null || p.especialidades().isBlank() ? "" : " (" + p.especialidades() + ")"))
                    .collect(Collectors.joining("\n"));
        });
    }

    @Tool("""
            Horarios libres para una cita con esos servicios, desde una fecha y por varios días. Indica qué días
            el negocio está CERRADO y cuáles están llenos. Cada hora dice quién puede atender.
            Úsala siempre antes de proponer horarios: nunca los inventes.""")
    public String horariosDisponibles(
            @P("ids de los servicios que quiere el cliente (de la herramienta servicios)") List<Long> servicios,
            @P("primer día a revisar, formato AAAA-MM-DD") String desde,
            @P("cuántos días revisar, de 1 a 7; normalmente 3") int dias,
            @P(value = "id del profesional si el cliente pidió a alguien; si no, omítelo", required = false) Long profesionalId) {
        return intentar(d -> {
            Map<Long, String> nombres = citas.profesionales(d.negocioSlug()).stream()
                    .collect(Collectors.toMap(CitasRecepcion.Profesional::id, CitasRecepcion.Profesional::nombre, (a, b) -> a));
            CitasRecepcion.Disponibilidad disp = citas.disponibilidad(d.negocioSlug(), servicios, desde,
                    Math.max(1, Math.min(dias, 7)), profesionalId);
            StringBuilder r = new StringBuilder("La cita dura " + duracion(disp.duracionMinutos()) + ".\n");
            for (Agenda.Dia dia : disp.dias()) {
                r.append(dia.nombre()).append(" (").append(dia.fecha()).append("): ");
                String aviso = dia.aviso() == null || dia.aviso().isBlank() ? "" : " (" + dia.aviso() + ")";
                if (!dia.abierto()) {
                    r.append("CERRADO, no se dan citas").append(aviso);
                } else if (dia.horarios().isEmpty()) {
                    r.append("abierto pero SIN horarios libres para esta cita").append(aviso);
                } else {
                    r.append(dia.horarios().stream().limit(MAX_HORAS_POR_DIA)
                            .map(h -> h.hora() + " (" + h.libres().stream().map(id -> nombres.getOrDefault(id, "id " + id))
                                    .collect(Collectors.joining(", ")) + ")")
                            .collect(Collectors.joining(", ")));
                    if (dia.horarios().size() > MAX_HORAS_POR_DIA) {
                        r.append(" y más tarde");
                    }
                }
                r.append("\n");
            }
            return r.toString().strip();
        });
    }

    @Tool("""
            Aparta la cita a nombre del cliente de esta conversación. Úsala SOLO después de que el cliente confirmó
            servicios, día, hora y (si aplica) profesional. Si responde que falta aceptar el aviso de privacidad, pídeselo.""")
    public String apartarCita(
            @P("ids de los servicios") List<Long> servicios,
            @P("día, formato AAAA-MM-DD") String fecha,
            @P("hora de inicio, formato HH:MM de 24 horas") String hora,
            @P(value = "id del profesional elegido; omítelo si le da igual", required = false) Long profesionalId,
            @P("nombre real del cliente para la cita") String nombreCliente,
            @P(value = "notas breves para el negocio, si el cliente las dio", required = false) String notas,
            @P("true solo si el cliente ya aceptó expresamente el aviso de privacidad en esta conversación") boolean aceptoAvisoPrivacidad) {
        return intentar(d -> {
            CitasRecepcion.Cita c = citas.reservar(new CitasRecepcion.Solicitud(d.negocioSlug(), d.telefono(), nombreCliente,
                    servicios, fecha, hora, profesionalId, notas, aceptoAvisoPrivacidad));
            return "Cita apartada. Folio " + c.folio() + ". " + c.cuando() + ". Servicios: " + c.servicios() + ".";
        });
    }

    @Tool("Citas próximas del cliente de esta conversación en este negocio, con su folio.")
    public String misCitas() {
        return intentar(d -> {
            List<CitasRecepcion.Cita> lista = citas.proximas(d.negocioSlug(), d.telefono());
            if (lista.isEmpty()) {
                return "El cliente no tiene citas próximas.";
            }
            return lista.stream().map(c -> "- Folio " + c.folio() + ": " + c.cuando() + " — " + c.servicios())
                    .collect(Collectors.joining("\n"));
        });
    }

    @Tool("Cancela una cita del cliente de esta conversación. Úsala solo después de que el cliente confirme cuál.")
    public String cancelarCita(@P("folio de la cita (de la herramienta misCitas)") String folio) {
        return intentar(d -> {
            CitasRecepcion.Cita c = citas.cancelar(d.negocioSlug(), d.telefono(), folio);
            return "Cita " + c.folio() + " cancelada; el horario quedó libre.";
        });
    }

    @Tool("""
            Crea un enlace personal para que el cliente vea y administre sus citas en el sitio sin contraseña.
            El enlace vale 15 minutos y un solo uso. Úsala si el cliente acepta tu ofrecimiento o pregunta cómo ver
            sus citas en línea.""")
    public String enlaceAcceso() {
        return intentar(d -> {
            EnlacesAcceso.Resultado r = enlaces.crear(d.telefono());
            if (r instanceof EnlacesAcceso.Enlace e) {
                return "Enlace (vale 15 minutos, un solo uso): " + e.url()
                        + (e.tieneContrasena() ? "" : ". Si quiere, dentro puede crear una contraseña para la próxima vez.");
            }
            if (r instanceof EnlacesAcceso.Demasiados) {
                return "Ya se mandaron varios enlaces en la última hora; que use el más reciente o lo pida más tarde.";
            }
            return "El cliente todavía no está registrado: quedará registrado al apartar su primera cita.";
        });
    }

    @Tool("""
            Pasa la conversación a una persona del negocio y deja de contestar en este chat por unas horas.
            Úsala cuando el cliente pida hablar con alguien, se queje, o pregunte algo que no puedes resolver
            con tus herramientas (precios especiales, promociones, dudas que no sean de la agenda).""")
    public String pasarAHumano(@P("motivo breve, para el equipo") String motivo) {
        return intentar(d -> {
            if (d.conversacionId() == null) {
                return "No se pudo pasar la conversación.";
            }
            QuarkusTransaction.requiringNew().run(() -> {
                WaConversacion c = WaConversacion.findById(d.conversacionId());
                c.humanoHasta = Instant.now().plus(Duration.ofHours(pausaHumanoHoras));
                c.actualizado = Instant.now();
            });
            return "Listo: el equipo del negocio atenderá esta conversación. Despídete brevemente diciendo que "
                    + "alguien del equipo le contestará pronto por este mismo chat.";
        });
    }

    // ------------------------------------------------------------------ apoyo

    private String intentar(Function<ContextoConversacion.Datos, String> accion) {
        ContextoConversacion.Datos d = contexto.actual().orElse(null);
        if (d == null) {
            return "Error: no hay conversación activa.";
        }
        try {
            return accion.apply(d);
        } catch (WebApplicationException e) {
            Object entidad = e.getResponse() == null ? null : e.getResponse().getEntity();
            return "No se pudo: " + (entidad instanceof Errores.Mensaje m ? m.mensaje() : "error " + e.getResponse().getStatus());
        }
    }

    static String duracion(int minutos) {
        int h = minutos / 60;
        int m = minutos % 60;
        return h == 0 ? m + " min" : m == 0 ? h + " h" : h + " h " + m + " min";
    }

    static String precio(BigDecimal precio, String unidad) {
        if (precio == null) {
            return "precio a consultar";
        }
        String p = "$" + precio.stripTrailingZeros().toPlainString();
        return unidad == null || unidad.isBlank() ? p : p + " " + unidad;
    }
}
