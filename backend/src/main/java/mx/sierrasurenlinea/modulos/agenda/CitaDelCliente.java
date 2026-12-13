package mx.sierrasurenlinea.modulos.agenda;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.avisos.BotonesDelCliente;
import mx.sierrasurenlinea.plataforma.avisos.Notificador;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;
import mx.sierrasurenlinea.plataforma.ordenes.PedidoCambioDeEstado;
import mx.sierrasurenlinea.plataforma.ordenes.PedidoLinea;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * La cita vista por el cliente, con el token de su recordatorio: la página pública
 * {@code /cita/<token>} y los botones de la plantilla de WhatsApp (Confirmar, Cambiar, Cancelar).
 * Corre dentro de la transacción de quien llama.
 */
@ApplicationScoped
public class CitaDelCliente implements BotonesDelCliente {

    /** Prefijo de los payloads de los botones de la agenda. */
    public static final String PREFIJO = "CITA:";
    public static final String CONFIRMAR = "CONFIRMAR";
    public static final String CAMBIAR = "CAMBIAR";
    public static final String CANCELAR = "CANCELAR";
    /** Botones del aviso de retoque. */
    public static final String RETOQUE_SI = "RETOQUE_SI";
    public static final String RETOQUE_NO = "RETOQUE_NO";
    /** Ya no quiere promociones (el aviso de retoque es una): se apaga su permiso. */
    public static final String RETOQUE_BAJA = "RETOQUE_BAJA";

    @ConfigProperty(name = "sierrasur.sitio.url", defaultValue = "https://sierrasurenlinea.com.mx")
    String sitio;

    @Inject
    Event<PedidoCambioDeEstado> cambios;

    @Inject
    Event<CitaContestada> contestadas;

    @Inject
    Notificador notificador;

    /** El cliente contestó su recordatorio; se avisa al negocio cuando ya se guardó. */
    public record CitaContestada(Long pedidoId, String aviso) {
    }

    void alContestar(@Observes(during = TransactionPhase.AFTER_SUCCESS) CitaContestada c) {
        CompletableFuture.runAsync(() -> notificador.citaDelCliente(c.pedidoId(), c.aviso()));
    }

    /** Lo que ve el cliente en la página de su cita. */
    public record CitaPublica(String folio, String negocioNombre, String negocioSlug, String negocioDireccion,
                              String negocioWhatsapp, String clienteNombre, List<String> servicios,
                              LocalDateTime inicio, LocalDateTime fin, String cuando, Long empleadoId,
                              String empleadoNombre,
                              /** ACTIVA, CANCELADA, REALIZADA o PASADA. */
                              String situacion,
                              /** CONFIRMADA, CAMBIO o CANCELADA; null si no ha contestado. */
                              String respuesta,
                              /** Bloques que ocupa (para pedir horarios libres al cambiarla). */
                              int bloques,
                              boolean puedeCambiar) {
    }

    public record NuevoHorario(String fecha, String hora, Long empleadoId) {
    }

    public static String payload(String accion, String token) {
        return PREFIJO + accion + ":" + token;
    }

    // ------------------------------------------------------------------ Página pública

    public CitaPublica detalle(String token) {
        RecordatorioCita r = recordatorio(token);
        return publica(cita(r), r);
    }

    public CitaPublica confirmar(String token) {
        RecordatorioCita r = recordatorio(token);
        Pedido p = cambiable(cita(r));
        r.contesto(RecordatorioCita.CONFIRMADA, Instant.now());
        anotar(p, "Confirmó la cita " + p.folio, p.cuando);
        contestadas.fire(new CitaContestada(p.id, "✅ " + p.clienteNombre + " confirmó su cita: " + p.cuando));
        return publica(p, r);
    }

    public CitaPublica cancelar(String token) {
        RecordatorioCita r = recordatorio(token);
        Pedido p = cambiable(cita(r));
        String antes = p.estado;
        p.estado = Pedido.CANCELADO;
        p.actualizado = Instant.now();
        cambios.fire(new PedidoCambioDeEstado(p, antes, p.estado)); // la agenda libera la hora
        r.contesto(RecordatorioCita.CANCELADA, Instant.now());
        anotar(p, "Canceló la cita " + p.folio + " desde su recordatorio", p.cuando);
        contestadas.fire(new CitaContestada(p.id, "❌ " + p.clienteNombre + " canceló su cita del " + p.cuando
                + ". El horario quedó libre."));
        return publica(p, r);
    }

    public CitaPublica cambiar(String token, NuevoHorario h) {
        RecordatorioCita r = recordatorio(token);
        Pedido p = cambiable(cita(r));
        if (h == null || h.fecha() == null || h.hora() == null) {
            throw Errores.de(Status.BAD_REQUEST, "Elige el día y la hora.");
        }
        LocalDate fecha;
        LocalTime hora;
        try {
            fecha = LocalDate.parse(h.fecha());
            hora = LocalTime.parse(h.hora());
        } catch (DateTimeParseException e) {
            throw Errores.de(Status.BAD_REQUEST, "Fecha u hora no válida.");
        }
        String antes = p.cuando;
        int bloques = bloques(p);
        Agenda.liberar(p);
        Agenda.apartar(p, fecha, hora, h.empleadoId(), bloques);
        try {
            CitaBloque.flush();
        } catch (RuntimeException e) {
            throw Errores.de(Status.CONFLICT, "Ese horario se acaba de ocupar. Elige otro.");
        }
        p.actualizado = Instant.now();
        r.contesto(RecordatorioCita.CAMBIO, Instant.now());
        anotar(p, "Cambió el horario de la cita " + p.folio + " desde su recordatorio", antes + " → " + p.cuando);
        contestadas.fire(new CitaContestada(p.id, "🔁 " + p.clienteNombre + " cambió su cita a " + p.cuando + " (antes: " + antes + ")"));
        return publica(p, r);
    }

    // ------------------------------------------------------------------ Botones de WhatsApp

    @Override
    public Optional<String> responder(Negocio n, String telefono, String payload) {
        if (payload == null || !payload.startsWith(PREFIJO)) {
            return Optional.empty();
        }
        String[] partes = payload.substring(PREFIJO.length()).split(":", 2);
        if (partes.length < 2) {
            return Optional.of("No encontré esa cita.");
        }
        Optional<RecordatorioCita> r = RecordatorioCita.porToken(partes[1]);
        Pedido p = r.map(x -> Pedido.<Pedido>findById(x.pedidoId)).orElse(null);
        String tel = Cliente.normalizarTelefono(telefono);
        if (p == null || !p.negocio.id.equals(n.id) || tel == null || !tel.equals(Cliente.normalizarTelefono(p.clienteTelefono))) {
            return Optional.of("No encontré esa cita a tu nombre.");
        }
        String token = partes[1];
        if (RETOQUE_BAJA.equals(partes[0])) {
            r.get().retoqueRespuesta = RecordatorioCita.NO;
            if (p.cliente != null && p.cliente.aceptaPromociones) {
                p.cliente.aceptaPromociones = false;
                p.cliente.promocionesCambio = Instant.now();
                anotar(p, "Ya no quiere recibir promociones (desde el aviso de retoque)", null);
            }
            return Optional.of("Listo, ya no te enviaremos avisos ni promociones. Tus citas y recordatorios siguen igual.");
        }
        if (RETOQUE_SI.equals(partes[0]) || RETOQUE_NO.equals(partes[0])) {
            boolean si = RETOQUE_SI.equals(partes[0]);
            r.get().retoqueRespuesta = si ? RecordatorioCita.APARTAR : RecordatorioCita.NO;
            anotar(p, si ? "Quiere apartar su retoque (aviso de la cita " + p.folio + ")"
                    : "No quiere retoque por ahora (aviso de la cita " + p.folio + ")", null);
            return Optional.of(si ? "¡Qué bien, " + primerNombre(p) + "! Aparta tu cita aquí: " + sitio + "/" + n.slug
                    : "Entendido, gracias. Aquí estaremos cuando lo necesites.");
        }
        try {
            return Optional.of(switch (partes[0]) {
                case CONFIRMAR -> {
                    confirmar(token);
                    yield "¡Gracias, " + primerNombre(p) + "! Tu cita en " + n.nombre + " quedó confirmada: "
                            + p.cuando + ". Te esperamos.";
                }
                case CANCELAR -> {
                    String cuando = p.cuando;
                    cancelar(token);
                    yield "Listo, cancelamos tu cita del " + cuando + ". Si quieres otro día, aparta aquí: "
                            + sitio + "/" + n.slug;
                }
                case CAMBIAR -> {
                    cambiable(p);
                    yield "Elige tu nuevo horario aquí: " + enlace(token);
                }
                default -> "No entendí esa opción. Puedes ver tu cita aquí: " + enlace(token);
            });
        } catch (WebApplicationException e) {
            return Optional.of(Errores.mensaje(e));
        }
    }

    public String enlace(String token) {
        return sitio + "/cita/" + token;
    }

    // ------------------------------------------------------------------ Apoyo

    private static RecordatorioCita recordatorio(String token) {
        return RecordatorioCita.porToken(token)
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No encontramos esa cita. Revisa el enlace."));
    }

    private static Pedido cita(RecordatorioCita r) {
        return Pedido.<Pedido>findByIdOptional(r.pedidoId).filter(p -> p.citaInicio != null)
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No encontramos esa cita. Revisa el enlace."));
    }

    /** Solo citas activas que aún no empiezan. */
    private static Pedido cambiable(Pedido p) {
        if (Pedido.CANCELADO.equals(p.estado)) {
            throw Errores.de(Status.CONFLICT, "Esa cita ya está cancelada.");
        }
        if (!p.activo() || !p.citaInicio.isAfter(Agenda.ahora())) {
            throw Errores.de(Status.CONFLICT, "Esa cita ya no se puede cambiar. Escríbele al negocio.");
        }
        return p;
    }

    private static int bloques(Pedido p) {
        return (int) Math.max(1, CitaBloque.count("pedido", p));
    }

    private static CitaPublica publica(Pedido p, RecordatorioCita r) {
        Negocio n = p.negocio;
        String situacion = Pedido.CANCELADO.equals(p.estado) ? "CANCELADA"
                : Pedido.ENTREGADO.equals(p.estado) ? "REALIZADA"
                : !p.citaInicio.isAfter(Agenda.ahora()) ? "PASADA" : "ACTIVA";
        List<String> servicios = PedidoLinea.<PedidoLinea>list("pedido = ?1 order by orden", p).stream()
                .map(l -> l.nombre).filter(Objects::nonNull).toList();
        return new CitaPublica(p.folio, n.nombre, n.slug, n.direccion, n.whatsapp, p.clienteNombre, servicios,
                p.citaInicio, p.citaFin, p.cuando, p.empleado == null ? null : p.empleado.id,
                p.empleado == null ? null : p.empleado.nombre, situacion, r.respuesta, bloques(p),
                "ACTIVA".equals(situacion) && p.activo());
    }

    private static String primerNombre(Pedido p) {
        String n = p.clienteNombre == null ? "" : p.clienteNombre.trim();
        return n.isEmpty() ? "" : n.split("\\s+")[0];
    }

    private static void anotar(Pedido p, String accion, String detalle) {
        if (p.cliente != null) {
            Bitacora.anotar(p.cliente, p.negocio, Bitacora.PEDIDO, p.id, accion, detalle);
        }
    }
}
