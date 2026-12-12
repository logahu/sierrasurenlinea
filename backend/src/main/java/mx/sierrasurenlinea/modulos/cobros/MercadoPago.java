package mx.sierrasurenlinea.modulos.cobros;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Llamadas a la API de Mercado Pago: conectar la cuenta de un negocio (OAuth), crear la preferencia de
 * pago (Checkout Pro), consultar un pago y reembolsarlo. Cada llamada de cobro usa el token del negocio,
 * así el dinero llega directo a su cuenta.
 *
 * <p>Sin {@code MP_CLIENT_ID} trabaja en <b>modo simulado</b> (desarrollo y pruebas): no llama a Mercado
 * Pago y guarda los pagos en memoria.
 */
@ApplicationScoped
public class MercadoPago {

    private static final Logger LOG = Logger.getLogger(MercadoPago.class);

    /** Tokens de la cuenta de un negocio. */
    public record Tokens(String accessToken, String refreshToken, String userId, long venceEnSegundos) {
    }

    /** Lo que se cobra. {@code cuotasMax} 1 = un solo pago. */
    public record Preferencia(String titulo, BigDecimal monto, String referencia, int cuotasMax, int cuotasDefault,
                              boolean sinEfectivo, OffsetDateTime vence, String urlRegreso, String urlAviso,
                              String nombreCliente) {
    }

    public record PreferenciaCreada(String id, String urlPago) {
    }

    /** Un pago según Mercado Pago. estado: approved, pending, in_process, rejected, cancelled, refunded, charged_back… */
    public record PagoMp(String id, String estado, String referencia, BigDecimal monto, int cuotas, String tipo) {
    }

    public static class ErrorMercadoPago extends RuntimeException {
        public final int codigo;

        public ErrorMercadoPago(int codigo, String mensaje) {
            super(mensaje);
            this.codigo = codigo;
        }
    }

    @ConfigProperty(name = "sierrasur.mp.client-id")
    Optional<String> clientId;

    @ConfigProperty(name = "sierrasur.mp.client-secret")
    Optional<String> clientSecret;

    @ConfigProperty(name = "sierrasur.mp.api-url", defaultValue = "https://api.mercadopago.com")
    String apiUrl;

    @ConfigProperty(name = "sierrasur.mp.auth-url", defaultValue = "https://auth.mercadopago.com.mx/authorization")
    String authUrl;

    @Inject
    ObjectMapper json;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    // Modo simulado
    private final Map<String, PagoMp> simulados = new ConcurrentHashMap<>();
    private final AtomicLong siguiente = new AtomicLong(9_000_000);

    public boolean simulado() {
        return clientId.map(String::isBlank).orElse(true);
    }

    /** A dónde se manda al negocio para que autorice; Mercado Pago regresa a {@code redirect} con ?code&state. */
    public String urlAutorizacion(String state, String redirect) {
        if (simulado()) {
            return redirect + "?code=SIMULADO&state=" + enc(state);
        }
        return authUrl + "?client_id=" + enc(clientId.get()) + "&response_type=code&platform_id=mp&state=" + enc(state)
                + "&redirect_uri=" + enc(redirect);
    }

    public Tokens intercambiarCodigo(String code, String redirect) {
        if (simulado()) {
            return new Tokens("sim-access-" + UUID.randomUUID(), "sim-refresh", "sim-" + siguiente.incrementAndGet(), 15_552_000);
        }
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("client_id", clientId.get());
        cuerpo.put("client_secret", clientSecret.orElse(""));
        cuerpo.put("grant_type", "authorization_code");
        cuerpo.put("code", code);
        cuerpo.put("redirect_uri", redirect);
        return tokens(llamar("POST", "/oauth/token", null, cuerpo, null));
    }

    public Tokens renovar(String refreshToken) {
        if (simulado()) {
            return new Tokens("sim-access-" + UUID.randomUUID(), refreshToken, null, 15_552_000);
        }
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("client_id", clientId.get());
        cuerpo.put("client_secret", clientSecret.orElse(""));
        cuerpo.put("grant_type", "refresh_token");
        cuerpo.put("refresh_token", refreshToken);
        return tokens(llamar("POST", "/oauth/token", null, cuerpo, null));
    }

    private static Tokens tokens(JsonNode r) {
        return new Tokens(r.path("access_token").asText(null), r.path("refresh_token").asText(null),
                r.hasNonNull("user_id") ? r.path("user_id").asText() : null, r.path("expires_in").asLong(15_552_000));
    }

    /** Correo o apodo de la cuenta, para mostrar en el panel cuál quedó conectada. */
    public String cuenta(String accessToken) {
        if (simulado()) {
            return "cuenta-simulada@mercadopago";
        }
        try {
            JsonNode r = llamar("GET", "/users/me", accessToken, null, null);
            String correo = r.path("email").asText("");
            return correo.isBlank() ? r.path("nickname").asText("Cuenta de Mercado Pago") : correo;
        } catch (ErrorMercadoPago e) {
            return "Cuenta de Mercado Pago";
        }
    }

    public PreferenciaCreada crearPreferencia(String accessToken, Preferencia p, String urlSimulada) {
        if (simulado()) {
            return new PreferenciaCreada("pref-sim-" + UUID.randomUUID(), urlSimulada);
        }
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", p.referencia());
        item.put("title", p.titulo());
        item.put("quantity", 1);
        item.put("currency_id", "MXN");
        item.put("unit_price", p.monto());
        Map<String, Object> metodos = new LinkedHashMap<>();
        metodos.put("installments", p.cuotasMax());
        metodos.put("default_installments", p.cuotasDefault());
        if (p.sinEfectivo()) {
            metodos.put("excluded_payment_types", List.of(Map.of("id", "ticket"), Map.of("id", "atm")));
        }
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("items", List.of(item));
        cuerpo.put("external_reference", p.referencia());
        cuerpo.put("payer", Map.of("name", p.nombreCliente()));
        cuerpo.put("payment_methods", metodos);
        cuerpo.put("back_urls", Map.of("success", p.urlRegreso(), "pending", p.urlRegreso(), "failure", p.urlRegreso()));
        cuerpo.put("auto_return", "approved");
        cuerpo.put("notification_url", p.urlAviso());
        cuerpo.put("expires", true);
        String vence = p.vence().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        cuerpo.put("expiration_date_to", vence);
        cuerpo.put("date_of_expiration", vence);
        JsonNode r = llamar("POST", "/checkout/preferences", accessToken, cuerpo, p.referencia() + "-" + p.cuotasMax());
        return new PreferenciaCreada(r.path("id").asText(), r.path("init_point").asText());
    }

    public PagoMp consultarPago(String accessToken, String pagoId) {
        if (simulado()) {
            PagoMp p = simulados.get(pagoId);
            if (p == null) {
                throw new ErrorMercadoPago(404, "Pago no encontrado");
            }
            return p;
        }
        JsonNode r = llamar("GET", "/v1/payments/" + enc(pagoId), accessToken, null, null);
        return new PagoMp(r.path("id").asText(), r.path("status").asText(), r.path("external_reference").asText(null),
                r.hasNonNull("transaction_amount") ? new BigDecimal(r.path("transaction_amount").asText()) : null,
                r.path("installments").asInt(1), r.path("payment_type_id").asText(null));
    }

    public void reembolsar(String accessToken, String pagoId) {
        if (simulado()) {
            PagoMp p = simulados.get(pagoId);
            if (p != null) {
                simulados.put(pagoId, new PagoMp(p.id(), "refunded", p.referencia(), p.monto(), p.cuotas(), p.tipo()));
            }
            return;
        }
        llamar("POST", "/v1/payments/" + enc(pagoId) + "/refunds", accessToken, Map.of(), "reembolso-" + pagoId);
    }

    /** Solo en modo simulado: registra un pago como si el cliente hubiera pagado en Mercado Pago. */
    public String simularPago(String referencia, BigDecimal monto, int cuotas, String estado, String tipo) {
        if (!simulado()) {
            throw new IllegalStateException("Solo en modo simulado");
        }
        String id = String.valueOf(siguiente.incrementAndGet());
        simulados.put(id, new PagoMp(id, estado, referencia, monto, cuotas, tipo));
        return id;
    }

    private JsonNode llamar(String metodo, String ruta, String token, Object cuerpo, String idempotencia) {
        try {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(apiUrl + ruta)).timeout(Duration.ofSeconds(20))
                    .header("Accept", "application/json");
            if (token != null) {
                b.header("Authorization", "Bearer " + token);
            }
            if (idempotencia != null) {
                b.header("X-Idempotency-Key", idempotencia);
            }
            if (cuerpo != null) {
                b.header("Content-Type", "application/json")
                        .method(metodo, HttpRequest.BodyPublishers.ofString(json.writeValueAsString(cuerpo)));
            } else {
                b.method(metodo, HttpRequest.BodyPublishers.noBody());
            }
            HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
            JsonNode respuesta = json.readTree(r.body() == null || r.body().isBlank() ? "{}" : r.body());
            if (r.statusCode() / 100 != 2) {
                String mensaje = respuesta.path("message").asText("Mercado Pago respondió " + r.statusCode());
                LOG.warnf("Mercado Pago %s %s → %d: %s", metodo, ruta, r.statusCode(), mensaje);
                throw new ErrorMercadoPago(r.statusCode(), mensaje);
            }
            return respuesta;
        } catch (ErrorMercadoPago e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ErrorMercadoPago(0, "Llamada interrumpida");
        } catch (Exception e) {
            throw new ErrorMercadoPago(0, "No se pudo llamar a Mercado Pago: " + e.getMessage());
        }
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    /** Para pruebas: lo que hay en memoria. */
    List<PagoMp> pagosSimulados() {
        return new ArrayList<>(simulados.values());
    }
}
