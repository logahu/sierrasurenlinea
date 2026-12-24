package mx.sierrasurenlinea.plataforma.pantallas;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

/**
 * Enlaces para dejar abierta en una TV la agenda o la base de un negocio. El enlace no es la sesión de
 * nadie: solo lee lo que cada módulo decide mostrar y se puede cancelar en cualquier momento. Corre
 * dentro de la transacción de quien llama.
 */
@ApplicationScoped
public class Pantallas {

    static final int MAXIMO_ACTIVAS = 5;
    private static final SecureRandom AZAR = new SecureRandom();

    @ConfigProperty(name = "sierrasur.sitio.url", defaultValue = "https://sierrasurenlinea.com.mx")
    String sitio;

    public record Pantalla(Long id, String nombre, Instant creado, Instant ultimoUso) {
    }

    /** Respuesta al crear: la única vez que se ve el enlace. */
    public record PantallaNueva(Long id, String nombre, String url) {
    }

    public List<Pantalla> activas(Negocio n, String modulo) {
        return PantallaTv.<PantallaTv>list("negocio = ?1 and modulo = ?2 and cancelada is null order by creado", n, modulo)
                .stream().map(p -> new Pantalla(p.id, p.nombre, p.creado, p.ultimoUso)).toList();
    }

    public PantallaNueva crear(Negocio n, String modulo, String nombre, Usuario quien) {
        if (PantallaTv.count("negocio = ?1 and modulo = ?2 and cancelada is null", n, modulo) >= MAXIMO_ACTIVAS) {
            throw Errores.de(Status.CONFLICT, "Ya hay " + MAXIMO_ACTIVAS + " pantallas. Cancela una que ya no uses.");
        }
        byte[] bytes = new byte[32];
        AZAR.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        PantallaTv p = new PantallaTv();
        p.negocio = n;
        p.modulo = modulo;
        p.nombre = nombre.trim();
        p.tokenHash = hash(token);
        p.creado = Instant.now();
        p.creadoPor = quien;
        p.persist();
        Bitacora.anotar(quien, n, Bitacora.NEGOCIO, n.id, "Creó la pantalla para TV «" + p.nombre + "»", queMuestra(modulo));
        return new PantallaNueva(p.id, p.nombre, sitio.replaceAll("/+$", "") + "/tv/" + modulo + "/" + token);
    }

    public void cancelar(Negocio n, String modulo, Long id, Usuario quien) {
        PantallaTv p = PantallaTv.<PantallaTv>find("id = ?1 and negocio = ?2 and modulo = ?3 and cancelada is null", id, n, modulo)
                .firstResultOptional().orElseThrow(() -> Errores.de(Status.NOT_FOUND, "Esa pantalla ya no está activa."));
        p.cancelada = Instant.now();
        Bitacora.anotar(quien, n, Bitacora.NEGOCIO, n.id, "Canceló la pantalla para TV «" + p.nombre + "»", queMuestra(modulo));
    }

    /** El negocio que muestra ese enlace, o 410 si se canceló, no existe o el negocio ya no usa el módulo. */
    public Negocio abrir(String token, String modulo) {
        PantallaTv p = token == null || token.length() < 20 || token.length() > 100 ? null
                : PantallaTv.<PantallaTv>find("tokenHash = ?1 and modulo = ?2", hash(token), modulo).firstResult();
        if (p == null || p.cancelada != null || !p.negocio.tieneModulo(modulo)) {
            throw Errores.de(Status.GONE, "Esta pantalla ya no está activa. Pide un enlace nuevo en el panel.");
        }
        Instant ahora = Instant.now();
        if (p.ultimoUso == null || p.ultimoUso.isBefore(ahora.minus(Duration.ofMinutes(10)))) {
            p.ultimoUso = ahora;
        }
        return p.negocio;
    }

    /** «Josefina Reyes López» → «Josefina R.»: la TV la puede ver cualquiera que esté en el local. */
    public static String nombreCorto(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            return "Cliente";
        }
        String[] p = nombre.trim().split("\\s+");
        return p.length == 1 ? p[0] : p[0] + " " + p[1].charAt(0) + ".";
    }

    /**
     * Lo de las cuentas de prueba solo sale mientras el negocio también está en pruebas: así se puede ver
     * la TV funcionando antes de publicarlo.
     */
    public static boolean seMuestra(Negocio n, boolean dePrueba) {
        return !dePrueba || Negocio.PRUEBAS.equals(n.estado);
    }

    private static String queMuestra(String modulo) {
        return Modulo.TAXIS.equals(modulo) ? "Base de taxis" : "Agenda";
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
