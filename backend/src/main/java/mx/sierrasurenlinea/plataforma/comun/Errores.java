package mx.sierrasurenlinea.plataforma.comun;

import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/** Errores del panel con un mensaje en español que la pantalla puede mostrar tal cual. */
public final class Errores {

    public record Mensaje(String mensaje) {
    }

    private Errores() {
    }

    public static WebApplicationException de(Response.Status estado, String mensaje) {
        return de(estado.getStatusCode(), mensaje);
    }

    /** El mensaje para el usuario de un error armado con {@link #de}; si no lo es, el de la excepción. */
    public static String mensaje(WebApplicationException e) {
        Response r = e.getResponse();
        return r != null && r.getEntity() instanceof Mensaje m ? m.mensaje() : e.getMessage();
    }

    public static WebApplicationException de(int estado, String mensaje) {
        return new WebApplicationException(Response.status(estado)
                .type(MediaType.APPLICATION_JSON)
                .entity(new Mensaje(mensaje))
                .build());
    }
}
