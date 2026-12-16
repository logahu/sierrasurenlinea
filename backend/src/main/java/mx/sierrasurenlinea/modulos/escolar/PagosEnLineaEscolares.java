package mx.sierrasurenlinea.modulos.escolar;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.comun.Hora;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.pagos.CobroEnLineaAprobado;
import mx.sierrasurenlinea.plataforma.pagos.CobroEnLineaReembolsado;
import mx.sierrasurenlinea.plataforma.pagos.CobrosEnLinea;
import org.jboss.logging.Logger;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Pago de colegiaturas desde el portal de padres. El tutor elige los cargos; se cobra con la cuenta de
 * Mercado Pago de la escuela (contrato {@link CobrosEnLinea}); al aprobarse se registra el recibo con
 * folio, forma EN_LINEA, y se aplica a esos cargos. Un reembolso cancela el recibo.
 */
@ApplicationScoped
public class PagosEnLineaEscolares {

    public static final String ORIGEN = "escolar";
    /** Cuánto dura el enlace: da tiempo de pagar en OXXO. */
    static final Duration VIGENCIA = Duration.ofDays(3);
    private static final Logger LOG = Logger.getLogger(PagosEnLineaEscolares.class);

    @Inject
    CobrosEnLinea cobros;

    @Inject
    Cobranza cobranza;

    public boolean aceptaPagos(Negocio n) {
        return cobros.aceptaPagos(n);
    }

    /** Crea el cobro de los cargos elegidos (vacío = todos los pendientes) y devuelve su token. */
    public String iniciar(Cliente c, AlumnoTutor at, List<Long> elegidos) {
        Alumno a = at.alumno;
        Negocio n = a.negocio;
        if (!cobros.aceptaPagos(n)) {
            throw Errores.de(Status.CONFLICT, "Esta escuela todavía no recibe pagos en línea. Paga en la caja de la escuela.");
        }
        cobranza.aplicarRecargos(n, a, Hora.hoy());
        List<Cargo> cargos = new ArrayList<>();
        if (elegidos == null || elegidos.isEmpty()) {
            cargos.addAll(Cargo.<Cargo>list("alumno = ?1 and estado = ?2 order by vence, id", a, Cargo.PENDIENTE));
        } else {
            for (Long id : new java.util.LinkedHashSet<>(elegidos)) {
                Cargo g = Cargo.findById(id);
                if (g == null || !g.alumno.id.equals(a.id)) {
                    throw Errores.de(Status.NOT_FOUND, "Ese cargo no es de " + a.nombreCompleto() + ".");
                }
                if (!Cargo.PENDIENTE.equals(g.estado)) {
                    throw Errores.de(Status.CONFLICT, "«" + g.descripcion + "» ya no está pendiente.");
                }
                cargos.add(g);
            }
        }
        cargos.removeIf(g -> g.saldo().signum() <= 0);
        if (cargos.isEmpty()) {
            throw Errores.de(Status.CONFLICT, "No hay nada pendiente por pagar.");
        }
        BigDecimal monto = cargos.stream().map(Cargo::saldo).reduce(BigDecimal.ZERO, BigDecimal::add);

        // Un enlace pendiente por alumno: si pide otro, el anterior se cancela.
        for (PagoEnLineaEscolar previo : PagoEnLineaEscolar.<PagoEnLineaEscolar>list("alumno = ?1 and estado = ?2",
                a, PagoEnLineaEscolar.PENDIENTE)) {
            cobros.cancelar(previo.token);
            previo.estado = PagoEnLineaEscolar.CANCELADO;
        }
        String concepto = a.nombreCompleto() + ": " + cargos.stream().map(g -> g.descripcion).collect(Collectors.joining(", "));
        String token = cobros.cobrar(new CobrosEnLinea.Cobro(n, ORIGEN, "alumno:" + a.id, concepto, monto,
                at.tutor.nombre, c.telefono, "/cuenta/escuela/" + a.id, VIGENCIA));
        PagoEnLineaEscolar p = new PagoEnLineaEscolar();
        p.negocio = n;
        p.alumno = a;
        p.tutor = at.tutor;
        p.token = token;
        p.conCargos(cargos.stream().map(g -> g.id).toList());
        p.monto = monto;
        p.persist();
        Bitacora.anotar(c, n, ConfiguracionEscolar.ENTIDAD, a.id, at.tutor.nombre + " inició un pago en línea de $"
                + ReglasDeCobranza.pesos(monto) + " para " + a.nombreCompleto(), concepto);
        return token;
    }

    /** Mercado Pago aprobó: recibo con folio aplicado a los cargos. Aguanta recibirlo dos veces. */
    void alAprobarse(@Observes CobroEnLineaAprobado e) {
        if (!ORIGEN.equals(e.origen())) {
            return;
        }
        PagoEnLineaEscolar p = PagoEnLineaEscolar.porToken(e.token()).orElse(null);
        if (p == null) {
            LOG.warnf("Pago en línea escolar %s sin registro en la escuela", e.token());
            return;
        }
        p = PagoEnLineaEscolar.findById(p.id, LockModeType.PESSIMISTIC_WRITE);
        if (p.pago != null) {
            return;
        }
        Cobranza.PagoAplicado r = cobranza.registrarPagoEnLinea(p.negocio, p.alumno, e.monto(),
                "Mercado Pago " + e.mpPagoId(), p.idsDeCargos());
        p.pago = r.pago();
        p.diferencia = r.diferencia();
        p.estado = PagoEnLineaEscolar.APLICADO;
        p.aplicado = Instant.now();
    }

    /** Se devolvió en Mercado Pago: se cancela el recibo y los cargos vuelven a quedar pendientes. */
    void alReembolsarse(@Observes CobroEnLineaReembolsado e) {
        if (!ORIGEN.equals(e.origen())) {
            return;
        }
        PagoEnLineaEscolar.porToken(e.token()).ifPresent(p -> {
            if (p.pago != null && !PagoEscolar.CANCELADO.equals(p.pago.estado)) {
                cobranza.cancelarPago(p.negocio, p.pago.id, "Reembolsado en Mercado Pago", null);
            }
            p.estado = PagoEnLineaEscolar.REEMBOLSADO;
        });
    }
}
