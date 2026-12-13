package mx.sierrasurenlinea.modulos.agenda;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import mx.sierrasurenlinea.plataforma.avisos.MensajesPorWhatsApp;
import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;
import mx.sierrasurenlinea.plataforma.ordenes.PedidoLinea;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Invita por WhatsApp a volver por un servicio cuando le toca (p. ej. el retoque de pestañas a los
 * 15 días), con botones «Apartar mi cita», «Ahora no» y «No recibir avisos». Es una promoción: solo a
 * clientes que aceptaron promociones (regla 6 del checklist legal). Solo para servicios con días de retoque
 * ({@link RetoqueDeServicio}) y citas ya realizadas; una vez por cita, y no si el cliente ya apartó
 * otra cita en el negocio. Se manda de {@link #DESDE} a {@link #HASTA} h, para no molestar de noche.
 */
@ApplicationScoped
public class AvisosDeRetoque {

    private static final Logger LOG = Logger.getLogger(AvisosDeRetoque.class);

    /** Si un aviso venció hace más de estos días ya no se manda (p. ej. al prender la función). */
    static final int DIAS_DE_GRACIA = 7;
    static final int DESDE = 10;
    static final int HASTA = 19;

    @ConfigProperty(name = "sierrasur.agenda.plantilla-retoque", defaultValue = "aviso_retoque")
    String plantilla;

    @Inject
    MensajesPorWhatsApp whatsapp;

    @Scheduled(every = "1h", delayed = "7m", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void cadaHora() {
        try {
            enviar(Agenda.ahora());
        } catch (RuntimeException e) {
            LOG.warn("No se pudieron enviar los avisos de retoque", e);
        }
    }

    private record Envio(Negocio negocio, String telefono, List<String> parametros, List<String> botones) {
    }

    /** Envía los avisos que tocan a la hora {@code ahora}; devuelve cuántos se enviaron. */
    public int enviar(LocalDateTime ahora) {
        if (ahora.getHour() < DESDE || ahora.getHour() >= HASTA) {
            return 0;
        }
        List<Long> pendientes = QuarkusTransaction.requiringNew().call(() -> pendientes(ahora.toLocalDate()));
        int enviados = 0;
        for (Long id : pendientes) {
            Envio e = QuarkusTransaction.requiringNew().call(() -> preparar(id));
            if (e == null) {
                continue;
            }
            boolean ok = whatsapp.plantilla(e.negocio(), e.telefono(), plantilla, e.parametros(), e.botones());
            QuarkusTransaction.requiringNew().run(() ->
                    RecordatorioCita.<RecordatorioCita>findById(id).retoqueEnviado = Instant.now()); // no se reintenta
            if (ok) {
                enviados++;
            }
        }
        return enviados;
    }

    /** Citas realizadas con un servicio de retoque cuyo aviso toca hoy (o tocó hace pocos días). */
    static List<Long> pendientes(LocalDate hoy) {
        Map<Long, Integer> dias = RetoqueDeServicio.<RetoqueDeServicio>listAll().stream()
                .collect(Collectors.toMap(r -> r.productoId, r -> r.dias));
        if (dias.isEmpty()) {
            return List.of();
        }
        int maximo = dias.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        LocalDateTime desde = hoy.minusDays(maximo + DIAS_DE_GRACIA).atStartOfDay();
        Map<Pedido, Integer> citas = new LinkedHashMap<>();
        for (PedidoLinea l : PedidoLinea.<PedidoLinea>list("producto.id in ?1 and pedido.estado = ?2 and pedido.citaInicio >= ?3"
                        + " and pedido.clienteTelefono is not null and pedido.cliente.aceptaPromociones = true and pedido.id not in"
                        + " (select r.pedidoId from RecordatorioCita r where r.retoqueEnviado is not null)",
                dias.keySet(), Pedido.ENTREGADO, desde)) {
            citas.merge(l.pedido, dias.get(l.producto.id), Math::min);
        }
        List<Long> r = new ArrayList<>();
        citas.forEach((p, d) -> {
            LocalDate toca = p.citaInicio.toLocalDate().plusDays(d);
            if (!toca.isAfter(hoy) && !toca.isBefore(hoy.minusDays(DIAS_DE_GRACIA)) && p.negocio.tieneModulo(Modulo.AGENDA)
                    && Pedido.count("negocio = ?1 and clienteTelefono = ?2 and citaInicio > ?3 and estado <> ?4",
                    p.negocio, p.clienteTelefono, p.citaInicio, Pedido.CANCELADO) == 0) {
                r.add(p.id);
            }
        });
        return r;
    }

    private Envio preparar(Long pedidoId) {
        Pedido p = Pedido.findById(pedidoId);
        if (p == null || p.cliente == null || !p.cliente.aceptaPromociones) {
            return null;
        }
        RecordatorioCita r = RecordatorioCita.de(p.id);
        if (r.retoqueEnviado != null) {
            return null;
        }
        List<Long> conRetoque = RetoqueDeServicio.<RetoqueDeServicio>listAll().stream().map(x -> x.productoId).toList();
        String servicio = PedidoLinea.<PedidoLinea>list("pedido = ?1 order by orden", p).stream()
                .filter(l -> l.producto != null && conRetoque.contains(l.producto.id))
                .map(l -> l.nombre).findFirst().orElse("tu servicio");
        String nombre = p.clienteNombre == null || p.clienteNombre.isBlank() ? "hola" : p.clienteNombre.trim().split("\\s+")[0];
        return new Envio(p.negocio, p.clienteTelefono, List.of(nombre, p.negocio.nombre, servicio),
                List.of(CitaDelCliente.payload(CitaDelCliente.RETOQUE_SI, r.token),
                        CitaDelCliente.payload(CitaDelCliente.RETOQUE_NO, r.token),
                        CitaDelCliente.payload(CitaDelCliente.RETOQUE_BAJA, r.token)));
    }
}
