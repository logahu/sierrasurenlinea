package mx.sierrasurenlinea.modulos.whatsapp;

import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Con quién está hablando la recepcionista mientras contesta un mensaje: negocio y teléfono del cliente.
 * Las herramientas lo toman de aquí, no de lo que diga el modelo, así que la IA no puede apartar en otro
 * negocio ni a nombre de otro teléfono.
 */
@ApplicationScoped
public class ContextoConversacion {

    public record Datos(Long conversacionId, String negocioSlug, String telefono) {
    }

    private final ThreadLocal<Datos> actual = new ThreadLocal<>();

    /** Ejecuta {@code accion} con este contexto y lo quita al terminar. */
    public <T> T con(Datos datos, Supplier<T> accion) {
        Datos antes = actual.get();
        actual.set(datos);
        try {
            return accion.get();
        } finally {
            if (antes == null) {
                actual.remove();
            } else {
                actual.set(antes);
            }
        }
    }

    public Optional<Datos> actual() {
        return Optional.ofNullable(actual.get());
    }
}
