package mx.sierrasurenlinea.modulos.agenda;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.CitaDto;
import mx.sierrasurenlinea.plataforma.avisos.Notificador;
import mx.sierrasurenlinea.plataforma.catalogo.model.ModoPedido;
import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.catalogo.model.Producto;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;
import mx.sierrasurenlinea.plataforma.ordenes.PedidoLinea;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Citas que captura el negocio en su agenda porque el cliente llamó o llegó al local. Siguen las
 * mismas reglas de horario que las citas en línea ({@link Agenda#apartar}), quedan confirmadas y no
 * crean cuenta de cliente. Corre dentro de la transacción de quien llama.
 */
@ApplicationScoped
public class CitasDelPanel {

    @Inject
    Notificador notificador;

    @Inject
    Event<CitaCapturada> capturada;

    public record Servicio(Long id, String nombre, String categoria, BigDecimal precio, String unidadPrecio, int minutos) {
    }

    /** Las horas en que cabe la cita un día; {@code aviso}: por qué está cerrado, si lo cerró el encargado. */
    public record Horarios(int duracionMinutos, boolean abierto, String aviso, List<Agenda.Horario> horarios) {
    }

    public record NuevaCita(
            @NotEmpty(message = "Elige al menos un servicio.") @Size(max = 10, message = "Son demasiados servicios.")
            List<Long> servicios,
            @NotBlank(message = "Elige el día.") String fecha,
            @NotBlank(message = "Elige la hora.") String hora,
            /** null = quien esté disponible. */
            Long empleadoId,
            @NotBlank(message = "Escribe el nombre.") @Size(max = 80, message = "El nombre es de máximo 80 letras.") String nombre,
            @NotBlank(message = "Escribe el teléfono.") String telefono,
            @Size(max = 500, message = "Las notas son de máximo 500 letras.") String notas) {
    }

    /** Ya guardada: a quién avisar. */
    record CitaCapturada(Long pedidoId, Long empleadoId, String titulo, String cuerpo) {
    }

    public List<Servicio> servicios(Negocio n) {
        conAgenda(n);
        int minutos = AgendaConfig.de(n).minutosCita;
        return Producto.<Producto>list("categoria.negocio = ?1 and disponible = true order by categoria.orden, nombre", n)
                .stream().map(p -> new Servicio(p.id, p.nombre, p.categoria.nombre, p.precio, p.unidadPrecio,
                        minutos * p.bloquesCita)).toList();
    }

    public Horarios horarios(Negocio n, List<Long> servicios, String fecha, Long empleadoId) {
        conAgenda(n);
        LocalDate dia = fecha(fecha);
        if (dia.isBefore(Agenda.ahora().toLocalDate())) {
            throw Errores.de(Status.BAD_REQUEST, "Ese día ya pasó.");
        }
        int minutos = AgendaConfig.de(n).minutosCita;
        int bloques = Agenda.bloquesDe(CitasRecepcion.lineas(n, servicios), minutos);
        Agenda.Dia d = Agenda.disponibilidad(n, dia, 1, bloques, empleadoId).get(0);
        return new Horarios(minutos * bloques, d.abierto(), d.aviso(), d.horarios());
    }

    public CitaDto crear(Negocio n, NuevaCita c, Usuario quien) {
        conAgenda(n);
        String telefono = Cliente.normalizarTelefono(c.telefono());
        if (telefono == null) {
            throw Errores.de(Status.BAD_REQUEST, "El teléfono debe tener 10 dígitos.");
        }
        LocalDate dia = fecha(c.fecha());
        LocalTime hora;
        try {
            hora = LocalTime.parse(c.hora());
        } catch (DateTimeParseException e) {
            throw Errores.de(Status.BAD_REQUEST, "Hora no válida.");
        }
        List<PedidoLinea> lineas = CitasRecepcion.lineas(n, c.servicios());

        Pedido p = new Pedido();
        p.negocio = n;
        p.modo = ModoPedido.CITA;
        p.origen = Pedido.PANEL;
        p.estado = Pedido.ACEPTADO; // la da el propio negocio: no hay nada que confirmar
        p.tipo = Pedido.tipoDe(ModoPedido.CITA, lineas);
        p.prueba = !n.publico();
        p.clienteNombre = c.nombre().trim();
        p.clienteTelefono = telefono;
        p.entrega = Pedido.RECOGER;
        p.entregar = "Visita al negocio";
        p.notas = c.notas() == null || c.notas().isBlank() ? null : c.notas().trim();
        p.totalEstimado = lineas.stream().map(PedidoLinea::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        p.mensaje = "Cita capturada en el panel: " + String.join(", ", lineas.stream().map(l -> l.nombre).toList());
        p.creado = Instant.now();
        p.actualizado = p.creado;
        p.persistAndFlush();
        p.folio = Pedido.folioDe(n, p.id);
        for (PedidoLinea l : lineas) {
            l.pedido = p;
            l.persist();
        }
        Agenda.apartar(p, dia, hora, c.empleadoId(), Agenda.bloquesDe(lineas, AgendaConfig.de(n).minutosCita));
        try {
            CitaBloque.flush();
        } catch (RuntimeException e) {
            if (Agenda.esChoque(e)) {
                throw Errores.de(Status.CONFLICT, "Ese horario se acaba de ocupar. Elige otro.");
            }
            throw e;
        }
        Bitacora.anotar(quien, n, Bitacora.PEDIDO, p.id, "Capturó la cita " + p.folio, p.cuando);
        if (!p.empleado.id.equals(quien.id)) {
            capturada.fire(new CitaCapturada(p.id, p.empleado.id,
                    (p.prueba ? "🧪 PRUEBA · " : "") + n.nombre + ": " + p.tipo + " · " + p.folio,
                    p.clienteNombre + " · " + p.cuando));
        }
        return PanelAgenda.citasDto(List.of(p), List.of()).get(0);
    }

    /** Con la cita ya guardada, avisa a quien la atiende. */
    void avisar(@Observes(during = TransactionPhase.AFTER_SUCCESS) CitaCapturada e) {
        CompletableFuture.runAsync(() -> notificador.aviso(e.empleadoId(), null, e.titulo(), e.cuerpo(),
                "pedido-" + e.pedidoId(), "/admin/agenda"));
    }

    private static void conAgenda(Negocio n) {
        if (!n.tieneModulo(Modulo.AGENDA) || !ModoPedido.CITA.equals(n.modoPedido())) {
            throw Errores.de(Status.NOT_FOUND, "Este negocio no tiene agenda de citas.");
        }
    }

    private static LocalDate fecha(String texto) {
        try {
            return LocalDate.parse(texto);
        } catch (DateTimeParseException | NullPointerException e) {
            throw Errores.de(Status.BAD_REQUEST, "Fecha no válida.");
        }
    }
}
