package mx.sierrasurenlinea.plataforma.seguridad;

import java.util.function.Supplier;
import io.quarkus.narayana.jta.QuarkusTransaction;
import mx.sierrasurenlinea.plataforma.comun.Errores;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import org.eclipse.microprofile.jwt.JsonWebToken;

/**
 * Quién hace la petición. El token dice quién es, pero el usuario se vuelve a
 * leer de la base en cada petición: si lo desactivan o le cambian el rol, su
 * sesión deja de servir en ese momento, sin esperar a que venza.
 */
@RequestScoped
public class SesionActual {

    @Inject
    JsonWebToken jwt;

    /** Claim con el id de la sesión (solo en roles con sesión única, ver {@link Usuario#sesionId}). */
    public static final String CLAIM_SESION = "sid";
    public static final String SESION_EN_OTRO_CELULAR =
            "Entraste con tu cuenta en otro celular y esta sesión se cerró. Vuelve a entrar si quieres usar este.";

    private Usuario usuario;

    public Usuario usuario() {
        if (usuario == null) {
            Usuario u = null;
            try {
                u = jwt.getSubject() == null ? null : Usuario.findById(Long.valueOf(jwt.getSubject()));
            } catch (NumberFormatException e) {
                // token con un sujeto que no es nuestro
            }
            if (u == null || !u.activo || !jwt.getGroups().contains(u.rol)) {
                throw Errores.de(Status.UNAUTHORIZED, "Tu sesión ya no es válida. Vuelve a entrar.");
            }
            if (!u.sesionVigente(sesionDelToken())) {
                throw Errores.de(Status.UNAUTHORIZED, SESION_EN_OTRO_CELULAR);
            }
            usuario = u;
        }
        return usuario;
    }

    /**
     * Para revisar permisos antes de algo que abre su propia transacción: corre en una corta y suelta la
     * conexión al terminar. No guarda al usuario, porque sus datos ya no servirían en la siguiente.
     */
    public <T> T alEntrar(Supplier<T> revision) {
        return QuarkusTransaction.requiringNew().call(() -> {
            try {
                return revision.get();
            } finally {
                usuario = null;
            }
        });
    }

    /** El negocio, si existe y el usuario puede editarlo. */
    public Negocio negocioEditable(String slug) {
        Negocio n = Negocio.porSlug(slug)
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe el negocio " + slug + "."));
        if (!usuario().puedeEditar(n)) {
            throw Errores.de(Status.FORBIDDEN, "Solo puedes editar tu negocio.");
        }
        return n;
    }

    /** La petición viene de la app Android del chofer (no del navegador). */
    public boolean esDeLaApp() {
        String sid = sesionDelToken();
        return sid != null && sid.equals(usuario().sesionAppId);
    }

    private String sesionDelToken() {
        Object c = jwt.getClaim(CLAIM_SESION);
        if (c instanceof jakarta.json.JsonString js) {
            return js.getString();
        }
        return c == null ? null : c.toString();
    }
}
