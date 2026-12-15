package mx.sierrasurenlinea.plataforma.catalogo.model;

import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.comun.Errores;

import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Instagram y Facebook del negocio. Se guarda lo mínimo y ya revisado (el usuario de Instagram, el
 * código de cada video, el enlace https de Facebook), así el sitio arma él mismo las direcciones y
 * nunca muestra un enlace a otro sitio.
 */
public final class RedesSociales {

    /** Máximo de videos de Instagram en la página del negocio. */
    public static final int MAX_VIDEOS = 6;

    private static final Pattern USUARIO = Pattern.compile("[A-Za-z0-9._]{1,30}");
    private static final Pattern CODIGO = Pattern.compile("[A-Za-z0-9_-]{5,40}");
    private static final Pattern VIDEO = Pattern.compile("^/(?:[A-Za-z0-9._]{1,30}/)?(?:p|reel|reels|tv)/([A-Za-z0-9_-]{5,40})/?$");
    private static final Set<String> HOSTS_IG = Set.of("instagram.com", "www.instagram.com", "m.instagram.com");
    private static final Set<String> HOSTS_FB = Set.of(
            "facebook.com", "www.facebook.com", "m.facebook.com", "web.facebook.com", "fb.com", "www.fb.com");
    /** Rutas de Instagram que no son una cuenta. */
    private static final Set<String> NO_CUENTA = Set.of("p", "reel", "reels", "tv", "stories", "explore", "accounts");

    private RedesSociales() {
    }

    /**
     * Usuario de Instagram a partir de «@florgonzalezlash», «florgonzalezlash» o el enlace del perfil.
     * Vacío → null (se quita).
     */
    public static String instagram(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String v = valor.trim();
        if (v.startsWith("@")) {
            v = v.substring(1);
        }
        if (!USUARIO.matcher(v).matches()) {
            URI u = uri(v.startsWith("http") ? v : "https://" + v);
            String[] partes = u == null ? new String[0] : (u.getPath() == null ? "" : u.getPath()).split("/");
            if (u == null || !HOSTS_IG.contains(host(u)) || partes.length < 2 || NO_CUENTA.contains(partes[1].toLowerCase(Locale.ROOT))) {
                throw Errores.de(Status.BAD_REQUEST,
                        "Instagram: escribe el usuario (@florgonzalezlash) o pega el enlace de su perfil.");
            }
            v = partes[1];
        }
        if (!USUARIO.matcher(v).matches() || v.startsWith(".") || v.endsWith(".")) {
            throw Errores.de(Status.BAD_REQUEST, "Instagram: ese usuario no es válido.");
        }
        return v.toLowerCase(Locale.ROOT);
    }

    /** Página de Facebook: solo https de facebook.com, sin los datos de seguimiento de la dirección. */
    public static String facebook(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String v = valor.trim();
        URI u = uri(v.startsWith("http") ? v : "https://" + v);
        String ruta = u == null || u.getPath() == null ? "" : u.getPath();
        if (u == null || !HOSTS_FB.contains(host(u)) || ruta.length() < 2 || v.length() > 300) {
            throw Errores.de(Status.BAD_REQUEST, "Facebook: pega el enlace de la página (https://www.facebook.com/…).");
        }
        String limpia = "https://www.facebook.com" + ruta.replaceAll("/+$", "");
        // profile.php necesita su id; cualquier otro dato de la dirección (mibextid, fbclid…) se quita.
        if (ruta.startsWith("/profile.php") && u.getRawQuery() != null) {
            Matcher m = Pattern.compile("(?:^|&)id=(\\d{1,20})").matcher(u.getRawQuery());
            if (!m.find()) {
                throw Errores.de(Status.BAD_REQUEST, "Facebook: pega el enlace completo del perfil.");
            }
            limpia += "?id=" + m.group(1);
        }
        if (limpia.length() > 200) {
            throw Errores.de(Status.BAD_REQUEST, "Facebook: el enlace es demasiado largo.");
        }
        return limpia;
    }

    /** Enlaces de reels o publicaciones de Instagram → códigos sin repetir separados por «|». */
    public static String videos(List<String> enlaces) {
        if (enlaces == null) {
            return null;
        }
        List<String> codigos = new ArrayList<>();
        for (String e : enlaces) {
            if (e == null || e.isBlank()) {
                continue;
            }
            String c = codigo(e.trim());
            if (!codigos.contains(c)) {
                codigos.add(c);
            }
        }
        if (codigos.size() > MAX_VIDEOS) {
            throw Errores.de(Status.BAD_REQUEST, "Pon hasta " + MAX_VIDEOS + " videos de Instagram.");
        }
        return codigos.isEmpty() ? null : String.join("|", codigos);
    }

    public static List<String> separar(String guardados) {
        return guardados == null || guardados.isBlank() ? List.of() : Arrays.asList(guardados.split("\\|"));
    }

    static String codigo(String enlace) {
        URI u = uri(enlace.startsWith("http") ? enlace : "https://" + enlace);
        if (u != null && HOSTS_IG.contains(host(u)) && u.getPath() != null && enlace.length() <= 300) {
            Matcher m = VIDEO.matcher(u.getPath());
            if (m.matches() && CODIGO.matcher(m.group(1)).matches()) {
                return m.group(1);
            }
        }
        throw Errores.de(Status.BAD_REQUEST,
                "Videos de Instagram: pega el enlace de cada reel o publicación (instagram.com/reel/… o instagram.com/p/…).");
    }

    private static URI uri(String v) {
        try {
            URI u = URI.create(v);
            return "https".equalsIgnoreCase(u.getScheme()) || "http".equalsIgnoreCase(u.getScheme()) ? u : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String host(URI u) {
        return u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.ROOT);
    }
}
