package mx.sierrasurenlinea.plataforma.seguridad;

/** Constantes del token de sesión (ver application.properties, sección Panel). */
public final class Jwts {
    /** Debe coincidir con mp.jwt.verify.issuer. */
    public static final String EMISOR = "sierrasurenlinea";

    private Jwts() {
    }
}
