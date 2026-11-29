package mx.turamohoy.clientes;

import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Enlaces de acceso sin contraseña para clientes que llegaron por WhatsApp. La recepcionista los manda al mismo
 * chat, así que solo los recibe el dueño del número. Un solo uso, caducan a los 15 minutos y hay un máximo por hora.
 */
@ApplicationScoped
public class EnlacesAcceso {

    public static final Duration VIGENCIA = Duration.ofMinutes(15);
    public static final int MAXIMO_POR_HORA = 3;
    private static final SecureRandom AZAR = new SecureRandom();

    /** Dirección pública del sitio (el frontend), sin "/" al final. */
    @ConfigProperty(name = "sierrasur.sitio.url", defaultValue = "https://sierrasurenlinea.com.mx")
    String sitio;

    public sealed interface Resultado permits Enlace, SinCliente, Demasiados {
    }

    public record Enlace(String url, boolean tieneContrasena) implements Resultado {
    }

    public record SinCliente() implements Resultado {
    }

    public record Demasiados() implements Resultado {
    }

    /** Crea un enlace para el cliente con ese teléfono (10 dígitos o como llega de WhatsApp). */
    public Resultado crear(String telefono) {
        String tel = Cliente.normalizarTelefono(telefono);
        return QuarkusTransaction.requiringNew().call(() -> {
            Cliente c = tel == null ? null : Cliente.porTelefono(tel).orElse(null);
            if (c == null || !c.activo) {
                return new SinCliente();
            }
            Instant ahora = Instant.now();
            if (AccesoCliente.count("cliente = ?1 and creado > ?2", c, ahora.minus(Duration.ofHours(1))) >= MAXIMO_POR_HORA) {
                return new Demasiados();
            }
            byte[] bytes = new byte[32];
            AZAR.nextBytes(bytes);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            AccesoCliente a = new AccesoCliente();
            a.cliente = c;
            a.tokenHash = hash(token);
            a.creado = ahora;
            a.expira = ahora.plus(VIGENCIA);
            a.persist();
            return new Enlace(sitio.replaceAll("/+$", "") + "/cuenta/acceso/" + token, c.tieneContrasena());
        });
    }

    /** Usa el token: devuelve el cliente si es válido (y lo marca como usado), o vacío. */
    Optional<Cliente> usar(String token) {
        if (token == null || token.length() < 20 || token.length() > 100) {
            return Optional.empty();
        }
        String h = hash(token);
        return QuarkusTransaction.requiringNew().call(() -> {
            AccesoCliente a = AccesoCliente.find("tokenHash", h).firstResult();
            Instant ahora = Instant.now();
            if (a == null || a.usado != null || !a.expira.isAfter(ahora) || !a.cliente.activo) {
                return Optional.<Cliente>empty();
            }
            a.usado = ahora;
            a.cliente.ultimoAcceso = ahora;
            mx.turamohoy.historial.Bitacora.anotar(a.cliente, null, mx.turamohoy.historial.Bitacora.CLIENTE, a.cliente.id,
                    "Entró con un enlace de WhatsApp", null);
            return Optional.of(a.cliente);
        });
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
