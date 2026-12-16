package mx.sierrasurenlinea.modulos.cobros;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.ordenes.PedidoCambioDeEstado;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.avisos.Notificador;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;
import mx.sierrasurenlinea.plataforma.pagos.CobroEnLineaAprobado;
import mx.sierrasurenlinea.plataforma.pagos.CobroEnLineaReembolsado;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/** Reglas de los cobros en línea: anticipos de citas, enlaces de pago y lo que avisa Mercado Pago. */
@ApplicationScoped
public class Cobros {

    @Inject
    jakarta.enterprise.event.Event<PedidoCambioDeEstado> cambios;

    @Inject
    jakarta.enterprise.event.Event<CobroEnLineaAprobado> aprobados;

    @Inject
    jakarta.enterprise.event.Event<CobroEnLineaReembolsado> reembolsados;

    private static final Logger LOG = Logger.getLogger(Cobros.class);

    /** Cuánto dura un enlace de pago de tratamiento. */
    public static final Duration VIGENCIA_ENLACE = Duration.ofDays(3);

    /** Una forma de pagar que se le ofrece al cliente. */
    public record Opcion(int cuotas, String titulo, String detalle) {
    }

    @ConfigProperty(name = "sierrasur.sitio.url", defaultValue = "https://sierrasurenlinea.com.mx")
    String sitioUrl;

    @ConfigProperty(name = "sierrasur.api.url")
    Optional<String> apiUrl;

    @Inject
    MercadoPago mp;

    @Inject
    Cifrado cifrado;

    @Inject
    Notificador notificador;

    /** Solo desarrollo y pruebas: sin MP_CLIENT_ID se puede «pagar» desde la página del cobro. */
    @ConfigProperty(name = "sierrasur.mp.permitir-simulacion", defaultValue = "false")
    boolean permitirSimulacion;

    /**
     * ¿Están configurados los cobros en este servidor? Hace falta la llave (para guardar tokens) y la app de
     * Mercado Pago; sin app solo funciona el modo simulado, y solo donde se permite (desarrollo y pruebas).
     */
    public boolean disponible() {
        return cifrado.listo() && (!mp.simulado() || permitirSimulacion);
    }

    public boolean simulado() {
        return mp.simulado();
    }

    public String sitio() {
        return sitioUrl.replaceAll("/+$", "");
    }

    /** URL pública del backend; si no está configurada, la de la petición. */
    public String api(String deLaPeticion) {
        return apiUrl.filter(s -> !s.isBlank()).orElse(deLaPeticion).replaceAll("/+$", "");
    }

    // ---------------------------------------------------------------- Cuenta de Mercado Pago

    public void guardarTokens(NegocioCobro c, MercadoPago.Tokens t) {
        c.accessToken = cifrado.cifrar(t.accessToken());
        if (t.refreshToken() != null) {
            c.refreshToken = cifrado.cifrar(t.refreshToken());
        }
        if (t.userId() != null) {
            c.mpUserId = t.userId();
        }
        c.tokenVence = Instant.now().plusSeconds(t.venceEnSegundos());
        c.actualizado = Instant.now();
    }

    /** Token vigente del negocio; si está por vencer (menos de 7 días) se renueva. */
    public String tokenDe(NegocioCobro c) {
        if (!c.conectado()) {
            throw Errores.de(Status.CONFLICT, "Este negocio no tiene conectada su cuenta de Mercado Pago.");
        }
        if (c.tokenVence != null && c.tokenVence.isBefore(Instant.now().plus(Duration.ofDays(7))) && c.refreshToken != null) {
            try {
                guardarTokens(c, mp.renovar(cifrado.descifrar(c.refreshToken)));
            } catch (MercadoPago.ErrorMercadoPago e) {
                LOG.warnf("No se pudo renovar el token de Mercado Pago del negocio %d: %s", c.negocioId, e.getMessage());
            }
        }
        return cifrado.descifrar(c.accessToken);
    }

    public void desconectar(NegocioCobro c) {
        c.accessToken = null;
        c.refreshToken = null;
        c.tokenVence = null;
        c.mpUserId = null;
        c.mpCuenta = null;
        c.conectado = null;
        c.actualizado = Instant.now();
    }

    // ---------------------------------------------------------------- Crear cobros

    /** La cita queda POR_PAGAR y con un anticipo pendiente que vence en los minutos configurados. */
    public Pago crearAnticipo(Pedido p, NegocioCobro c) {
        p.estado = Pedido.POR_PAGAR;
        Pago g = nuevo(p.negocio, Pago.ANTICIPO, "Anticipo de cita · " + p.cuando, c.anticipoMonto,
                p.clienteNombre, p.clienteTelefono, true, Duration.ofMinutes(Math.max(5, c.anticipoMinutos)));
        g.pedido = p;
        g.prueba = p.prueba;
        g.persist();
        return g;
    }

    public Pago crearTratamiento(Negocio n, String concepto, BigDecimal monto, String nombre, String telefono,
                                 boolean soloUnPago) {
        Pago g = nuevo(n, Pago.TRATAMIENTO, concepto, monto, nombre, telefono, soloUnPago, VIGENCIA_ENLACE);
        g.persist();
        return g;
    }

    private static Pago nuevo(Negocio n, String tipo, String concepto, BigDecimal monto, String nombre, String telefono,
                              boolean soloUnPago, Duration vigencia) {
        Pago g = new Pago();
        g.negocio = n;
        g.tipo = tipo;
        g.token = Cifrado.tokenAleatorio();
        g.concepto = concepto.length() > 160 ? concepto.substring(0, 160) : concepto;
        g.monto = monto.setScale(2, RoundingMode.HALF_UP);
        g.clienteNombre = nombre;
        g.clienteTelefono = telefono;
        g.soloUnPago = soloUnPago;
        g.creado = Instant.now();
        g.actualizado = g.creado;
        g.vence = g.creado.plus(vigencia);
        return g;
    }

    // ---------------------------------------------------------------- Pagar

    /** Formas de pago para este cobro: un solo pago siempre; meses sin intereses si el negocio los activó. */
    public List<Opcion> opciones(Pago g) {
        List<Opcion> lista = new ArrayList<>();
        boolean anticipo = Pago.ANTICIPO.equals(g.tipo);
        lista.add(new Opcion(1, "Un solo pago", "$" + pesos(g.monto)
                + (anticipo ? " · tarjeta o transferencia" : " · tarjeta, transferencia u OXXO")));
        if (!anticipo && !g.soloUnPago) {
            NegocioCobro c = NegocioCobro.findById(g.negocio.id);
            if (c != null) {
                for (int m : c.plazosPara(g.monto)) {
                    BigDecimal mensual = g.monto.divide(BigDecimal.valueOf(m), 2, RoundingMode.HALF_UP);
                    lista.add(new Opcion(m, m + " meses sin intereses", "$" + pesos(mensual) + " al mes · tarjeta de crédito"));
                }
            }
        }
        return lista;
    }

    /** Crea la preferencia en Mercado Pago (con el token del negocio) y devuelve a dónde mandar al cliente. */
    public String checkout(Pago g, int cuotas, String api) {
        if (!Pago.PENDIENTE.equals(g.estado)) {
            throw Errores.de(Status.CONFLICT, "Este cobro ya no está pendiente.");
        }
        if (g.vence.isBefore(Instant.now())) {
            throw Errores.de(Status.GONE, "Este enlace de pago ya venció. Pide uno nuevo al negocio.");
        }
        if (opciones(g).stream().noneMatch(o -> o.cuotas() == cuotas)) {
            throw Errores.de(Status.BAD_REQUEST, "Esa forma de pago no está disponible.");
        }
        NegocioCobro c = NegocioCobro.findById(g.negocio.id);
        if (c == null || !c.conectado()) {
            throw Errores.de(Status.CONFLICT, "El negocio todavía no puede recibir pagos en línea.");
        }
        String regreso = sitio() + "/pago/" + g.token;
        MercadoPago.Preferencia pref = new MercadoPago.Preferencia(
                g.negocio.nombre + " · " + g.concepto, g.monto, g.token, cuotas, cuotas,
                Pago.ANTICIPO.equals(g.tipo), g.vence.atOffset(ZoneOffset.UTC), regreso,
                api + "/api/mercadopago/aviso/" + g.token, g.clienteNombre);
        MercadoPago.PreferenciaCreada r;
        try {
            r = mp.crearPreferencia(tokenDe(c), pref, regreso + "?simulado=" + cuotas);
        } catch (MercadoPago.ErrorMercadoPago e) {
            throw Errores.de(Status.BAD_GATEWAY, "Mercado Pago no respondió. Intenta de nuevo en un momento.");
        }
        g.mpPreferencia = r.id();
        g.actualizado = Instant.now();
        return r.urlPago();
    }

    // ---------------------------------------------------------------- Lo que dice Mercado Pago

    /** Resultado de revisar un pago: si una cita quedó confirmada, hay que avisar al negocio. */
    public record Revision(boolean cambio, Long citaConfirmada) {
    }

    /**
     * Consulta el pago en Mercado Pago (nunca se confía en lo que dice el navegador o el aviso) y
     * actualiza el cobro. El pago debe ser de la cuenta del negocio y llevar este cobro como referencia.
     */
    public Revision revisar(String token, String mpPagoId) {
        if (mpPagoId == null || !mpPagoId.matches("\\d{1,20}")) {
            return new Revision(false, null);
        }
        Revision r = QuarkusTransaction.requiringNew().call(() -> {
            Pago g = Pago.porToken(token).orElse(null);
            if (g == null) {
                return new Revision(false, null);
            }
            g = Pago.findById(g.id, LockModeType.PESSIMISTIC_WRITE);
            NegocioCobro c = NegocioCobro.findById(g.negocio.id);
            if (c == null || !c.conectado()) {
                return new Revision(false, null);
            }
            MercadoPago.PagoMp p;
            try {
                p = mp.consultarPago(tokenDe(c), mpPagoId);
            } catch (MercadoPago.ErrorMercadoPago e) {
                LOG.infof("No se pudo consultar el pago %s de Mercado Pago: %s", mpPagoId, e.getMessage());
                return new Revision(false, null);
            }
            if (!g.token.equals(p.referencia())) {
                LOG.warnf("El pago %s de Mercado Pago no corresponde al cobro %d", mpPagoId, g.id);
                return new Revision(false, null);
            }
            return aplicar(g, p);
        });
        if (r.citaConfirmada() != null) {
            Long id = r.citaConfirmada();
            CompletableFuture.runAsync(() -> notificador.pedidoNuevo(id));
        }
        return r;
    }

    private Revision aplicar(Pago g, MercadoPago.PagoMp p) {
        g.mpEstado = p.estado();
        g.actualizado = Instant.now();
        switch (p.estado()) {
            case "approved" -> {
                if (Pago.APROBADO.equals(g.estado) || Pago.REEMBOLSADO.equals(g.estado)) {
                    return new Revision(false, null);
                }
                if (p.monto() != null && p.monto().compareTo(g.monto) != 0) {
                    LOG.warnf("El pago %s trae un monto distinto al cobro %d", p.id(), g.id);
                    return new Revision(false, null);
                }
                boolean tarde = !Pago.PENDIENTE.equals(g.estado);
                g.estado = Pago.APROBADO;
                g.tarde = tarde;
                g.mpPagoId = p.id();
                g.cuotas = p.cuotas();
                g.forma = forma(p);
                g.pagado = Instant.now();
                if (g.origen != null) {
                    aprobados.fire(new CobroEnLineaAprobado(g.negocio.id, g.origen, g.origenRef, g.token, g.monto,
                            g.forma, g.mpPagoId, g.pagado, g.tarde));
                }
                Pedido cita = g.pedido;
                if (cita != null && Pedido.POR_PAGAR.equals(cita.estado)) {
                    cita.estado = Pedido.NUEVO;
                    cita.actualizado = Instant.now();
                    cambios.fire(new PedidoCambioDeEstado(cita, Pedido.POR_PAGAR, cita.estado));
                    return new Revision(true, cita.id);
                }
                if (cita != null && Pedido.CANCELADO.equals(cita.estado)) {
                    g.tarde = true;
                }
                return new Revision(true, null);
            }
            case "refunded", "charged_back" -> {
                if (Pago.APROBADO.equals(g.estado)) {
                    reembolsado(g);
                    return new Revision(true, null);
                }
                return new Revision(false, null);
            }
            default -> {
                return new Revision(false, null); // pending, in_process, rejected…: el cobro sigue pendiente
            }
        }
    }

    /** El pago aprobado quedó reembolsado (desde el panel o porque así lo dice Mercado Pago). */
    public void reembolsado(Pago g) {
        g.estado = Pago.REEMBOLSADO;
        g.actualizado = Instant.now();
        if (g.origen != null) {
            reembolsados.fire(new CobroEnLineaReembolsado(g.negocio.id, g.origen, g.origenRef, g.token));
        }
    }

    static String forma(MercadoPago.PagoMp p) {
        if (p.cuotas() > 1) {
            return p.cuotas() + " meses sin intereses";
        }
        String medio = switch (p.tipo() == null ? "" : p.tipo()) {
            case "credit_card" -> "tarjeta de crédito";
            case "debit_card", "prepaid_card" -> "tarjeta de débito";
            case "ticket", "atm" -> "efectivo (OXXO)";
            case "bank_transfer" -> "transferencia";
            case "account_money" -> "saldo de Mercado Pago";
            default -> "Mercado Pago";
        };
        return "Un pago · " + medio;
    }

    // ---------------------------------------------------------------- Vencimientos

    /** Cada minuto: los cobros pendientes que vencieron; las citas sin anticipo liberan su horario. */
    @Scheduled(every = "60s", delayed = "30s", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void vencerPendientes() {
        vencer(Instant.now());
    }

    public int vencer(Instant ahora) {
        return QuarkusTransaction.requiringNew().call(() -> {
            List<Pago> vencidos = Pago.list("estado = ?1 and vence < ?2", Pago.PENDIENTE, ahora);
            for (Pago g : vencidos) {
                g.estado = Pago.VENCIDO;
                g.actualizado = ahora;
                Pedido cita = g.pedido;
                if (cita != null && Pedido.POR_PAGAR.equals(cita.estado)) {
                    cita.estado = Pedido.CANCELADO;
                    cita.actualizado = ahora;
                    // La agenda libera la hora de la cita que no se pagó.
                    cambios.fire(new PedidoCambioDeEstado(cita, Pedido.POR_PAGAR, cita.estado));
                }
            }
            return vencidos.size();
        });
    }

    public static String pesos(BigDecimal m) {
        BigDecimal v = m.stripTrailingZeros();
        if (v.scale() < 0) {
            v = v.setScale(0);
        }
        java.text.NumberFormat f = java.text.NumberFormat.getNumberInstance(java.util.Locale.forLanguageTag("es-MX"));
        f.setMinimumFractionDigits(v.scale() > 0 ? 2 : 0);
        f.setMaximumFractionDigits(2);
        return f.format(v);
    }
}
