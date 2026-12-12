package mx.sierrasurenlinea.plataforma.catalogo.model;

import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.comun.Errores;

import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Videos de YouTube de un negocio: el de presentación (con el fragmento que se repite en silencio
 * arriba de su página) y los de «Así trabajamos». Se guarda solo el id de 11 caracteres, así el
 * sitio arma la dirección de youtube-nocookie y nunca muestra un enlace que no sea de YouTube.
 */
public final class VideosYoutube {

    /** Máximo de videos en «Así trabajamos». */
    public static final int MAX_PROCESO = 6;
    /** El fragmento que se repite arriba no pasa de 30 segundos. */
    public static final int MAX_FRAGMENTO = 30;

    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_-]{11}");
    private static final Set<String> HOSTS = Set.of(
            "youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be", "www.youtube-nocookie.com");

    private VideosYoutube() {
    }

    /**
     * Id del video a partir de lo que pegue el dueño: el enlace de «Compartir» (youtu.be/…), el de
     * la barra (watch?v=…), el de un Short (/shorts/…) o el id solo. null o vacío → null.
     */
    public static String id(String enlace, String campo) {
        if (enlace == null || enlace.isBlank()) {
            return null;
        }
        String e = enlace.trim();
        if (ID.matcher(e).matches()) {
            return e;
        }
        try {
            URI u = URI.create(e);
            String host = u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.ROOT);
            if (!"https".equalsIgnoreCase(u.getScheme()) && !"http".equalsIgnoreCase(u.getScheme())
                    || !HOSTS.contains(host) || e.length() > 300) {
                throw new IllegalArgumentException();
            }
            String path = u.getPath() == null ? "" : u.getPath();
            String candidato = null;
            if (host.equals("youtu.be")) {
                candidato = path.substring(1);
            } else if (path.equals("/watch") && u.getRawQuery() != null) {
                for (String par : u.getRawQuery().split("&")) {
                    if (par.startsWith("v=")) {
                        candidato = par.substring(2);
                    }
                }
            } else {
                for (String prefijo : List.of("/shorts/", "/embed/", "/live/")) {
                    if (path.startsWith(prefijo)) {
                        candidato = path.substring(prefijo.length());
                    }
                }
            }
            if (candidato == null) {
                throw new IllegalArgumentException();
            }
            int fin = candidato.indexOf('/');
            candidato = fin < 0 ? candidato : candidato.substring(0, fin);
            if (!ID.matcher(candidato).matches()) {
                throw new IllegalArgumentException();
            }
            return candidato;
        } catch (IllegalArgumentException | IndexOutOfBoundsException ex) {
            throw Errores.de(Status.BAD_REQUEST,
                    campo + ": pega el enlace de YouTube del video (youtube.com/watch?v=…, youtu.be/… o youtube.com/shorts/…).");
        }
    }

    /** Lista de enlaces → ids sin repetir, separados por «|» para guardarse; vacía → null. */
    public static String lista(List<String> enlaces) {
        if (enlaces == null) {
            return null;
        }
        List<String> ids = new ArrayList<>();
        for (String enlace : enlaces) {
            String id = id(enlace, "Video de «Así trabajamos»");
            if (id != null && !ids.contains(id)) {
                ids.add(id);
            }
        }
        if (ids.size() > MAX_PROCESO) {
            throw Errores.de(Status.BAD_REQUEST, "Pon hasta " + MAX_PROCESO + " videos en «Así trabajamos».");
        }
        return ids.isEmpty() ? null : String.join("|", ids);
    }

    public static List<String> separar(String guardados) {
        return guardados == null || guardados.isBlank() ? List.of() : Arrays.asList(guardados.split("\\|"));
    }

    /** Valida el fragmento (segundos). Los dos vacíos = del segundo 0 al 10. */
    public static void validarFragmento(Integer inicio, Integer fin) {
        if (inicio == null && fin == null) {
            return;
        }
        int i = inicio == null ? 0 : inicio;
        if (i < 0 || fin == null || fin <= i) {
            throw Errores.de(Status.BAD_REQUEST, "El fragmento del video debe terminar después de donde empieza.");
        }
        if (fin - i > MAX_FRAGMENTO) {
            throw Errores.de(Status.BAD_REQUEST, "El fragmento del video puede durar hasta " + MAX_FRAGMENTO + " segundos.");
        }
    }
}
