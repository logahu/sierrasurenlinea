package mx.sierrasurenlinea.plataforma.comun;

import io.vertx.core.http.HttpServerRequest;

/**
 * IP real del visitante para los frenos contra abusos.
 *
 * <p>Render está detrás de Cloudflare: Cloudflare pone {@code True-Client-IP} y {@code CF-Connecting-IP}
 * con la IP que vio y sobrescribe lo que mande el cliente, así que son confiables. {@code X-Forwarded-For}
 * NO lo es: Render no lo limpia, solo agrega al final, y el primer valor lo escribe quien quiera.
 * Por eso, si no vienen las de Cloudflare, se usa el <em>último</em> valor (el que agregó el proxy).
 */
public final class IpCliente {

    private IpCliente() {
    }

    public static String de(HttpServerRequest peticion) {
        if (peticion == null) {
            return null;
        }
        return de(peticion.getHeader("True-Client-IP"), peticion.getHeader("CF-Connecting-IP"),
                peticion.getHeader("X-Forwarded-For"),
                peticion.remoteAddress() == null ? null : peticion.remoteAddress().host());
    }

    static String de(String trueClientIp, String cfConnectingIp, String reenviada, String remota) {
        if (lleno(trueClientIp)) {
            return trueClientIp.trim();
        }
        if (lleno(cfConnectingIp)) {
            return cfConnectingIp.trim();
        }
        if (lleno(reenviada)) {
            String[] partes = reenviada.split(",");
            for (int i = partes.length - 1; i >= 0; i--) {
                if (lleno(partes[i])) {
                    return partes[i].trim();
                }
            }
        }
        return remota;
    }

    private static boolean lleno(String s) {
        return s != null && !s.isBlank();
    }
}
