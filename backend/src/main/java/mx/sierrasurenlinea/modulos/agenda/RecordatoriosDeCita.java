package mx.sierrasurenlinea.modulos.agenda;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import mx.sierrasurenlinea.plataforma.avisos.MensajesPorWhatsApp;
import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Manda por WhatsApp el recordatorio de las citas del día siguiente, con botones Confirmar, Cambiar
 * horario y Cancelar. Solo en los negocios que lo prendieron ({@code agenda_config.recordatorios})
 * y que tienen su número de WhatsApp conectado. Cada cita recibe a lo más un recordatorio.
 *
 * <p>Corre cada hora (para que la base de Neon pueda dormirse entre corridas): manda el de las citas
 * que empiezan en las próximas 24 h, salvo las que se apartaron hace menos de {@link #HORAS_MINIMAS} h.
 */
@ApplicationScoped
public class RecordatoriosDeCita {

    private static final Logger LOG = Logger.getLogger(RecordatoriosDeCita.class);

    /** Con cuánta anticipación se recuerda la cita. */
    static final int HORAS_ANTES = 24;
    /** Una cita apartada hace menos de esto no necesita recordatorio (el cliente la acaba de hacer). */
    static final int HORAS_MINIMAS = 12;

    @ConfigProperty(name = "sierrasur.agenda.plantilla-recordatorio", defaultValue = "recordatorio_cita")
    String plantilla;

    @Inject
    MensajesPorWhatsApp whatsapp;

    @Scheduled(every = "1h", delayed = "5m", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void cadaHora() {
        try {
            enviar(Agenda.ahora());
        } catch (RuntimeException e) {
            LOG.warn("No se pudieron enviar los recordatorios de cita", e);
        }
    }

    /** Lo que se envía por cada cita, armado dentro de una transacción. */
    private record Envio(Long pedidoId, Negocio negocio, String telefono, List<String> parametros, List<String> botones) {
    }

    /** Envía los recordatorios pendientes a la hora {@code ahora}; devuelve cuántos se enviaron. */
    public int enviar(LocalDateTime ahora) {
        List<Long> pendientes = QuarkusTransaction.requiringNew().call(() -> pendientes(ahora));
        int enviados = 0;
        for (Long id : pendientes) {
            Envio e = QuarkusTransaction.requiringNew().call(() -> preparar(id));
            if (e == null) {
                continue;
            }
            boolean ok = whatsapp.plantilla(e.negocio(), e.telefono(), plantilla, e.parametros(), e.botones());
            QuarkusTransaction.requiringNew().run(() -> {
                RecordatorioCita r = RecordatorioCita.findById(id);
                r.enviado = Instant.now(); // aunque falle: no se reintenta para no mandarlo dos veces
                r.canal = ok ? RecordatorioCita.WHATSAPP : null;
            });
            if (ok) {
                enviados++;
            }
        }
        return enviados;
    }

    /** Citas activas que empiezan en las próximas 24 h, de negocios con recordatorios, sin recordatorio enviado. */
    static List<Long> pendientes(LocalDateTime ahora) {
        List<Long> negocios = AgendaConfig.<AgendaConfig>list("recordatorios = true").stream().map(c -> c.negocioId).toList();
        if (negocios.isEmpty()) {
            return List.of();
        }
        Instant apartadaAntesDe = ahora.minusHours(HORAS_MINIMAS).atZone(Agenda.ZONA).toInstant();
        List<Long> r = new ArrayList<>();
        for (Pedido p : Pedido.<Pedido>list("negocio.id in ?1 and citaInicio > ?2 and citaInicio <= ?3 and estado in ?4"
                        + " and creado <= ?5 and clienteTelefono is not null"
                        + " and id not in (select x.pedidoId from RecordatorioCita x where x.enviado is not null)",
                negocios, ahora, ahora.plusHours(HORAS_ANTES), List.of(Pedido.NUEVO, Pedido.ACEPTADO), apartadaAntesDe)) {
            if (p.negocio.tieneModulo(Modulo.AGENDA)) {
                r.add(p.id);
            }
        }
        return r;
    }

    private Envio preparar(Long pedidoId) {
        Pedido p = Pedido.findById(pedidoId);
        if (p == null || !p.activo()) {
            return null;
        }
        RecordatorioCita r = RecordatorioCita.de(p.id);
        if (r.enviado != null) {
            return null;
        }
        String nombre = p.clienteNombre == null || p.clienteNombre.isBlank() ? "hola" : p.clienteNombre.trim().split("\\s+")[0];
        return new Envio(p.id, p.negocio, p.clienteTelefono,
                List.of(nombre, p.negocio.nombre, p.cuando),
                List.of(CitaDelCliente.payload(CitaDelCliente.CONFIRMAR, r.token),
                        CitaDelCliente.payload(CitaDelCliente.CAMBIAR, r.token),
                        CitaDelCliente.payload(CitaDelCliente.CANCELAR, r.token)));
    }
}
