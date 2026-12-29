package mx.sierrasurenlinea.modulos.whatsapp;

import java.util.List;
import java.util.Optional;

/**
 * Quien decide qué contestar a un mensaje de WhatsApp. {@link RecepcionistaEco} repite el mensaje (solo
 * pruebas); {@link RecepcionistaIA} es el agente con las herramientas de la agenda.
 *
 * <p>Se llama <b>fuera</b> de cualquier transacción: la respuesta de la IA puede tardar varios segundos.
 */
public interface Recepcionista {

    /** Una línea del historial reciente, del más antiguo al más nuevo. */
    record Linea(String quien, String texto) {
    }

    /** Cómo habla la recepcionista de ese negocio. {@code giro} y {@code reglas} pueden ser null. */
    record Estilo(String giro, boolean deUsted, String reglas) {
    }

    /**
     * Lo que hace falta para contestar, ya cargado de la base.
     *
     * @param negocioMapa enlace de Google Maps del negocio (null si no tiene ubicación)
     * @param telefono   10 dígitos del cliente (null si no es un número de México)
     * @param historial  mensajes anteriores de la conversación (sin el actual)
     */
    record Peticion(Long conversacionId, Estilo estilo, String negocioSlug, String negocioNombre, String negocioDireccion,
                    String negocioMapa, String negocioHorario, String telefono, String nombrePerfil, String tipo,
                    String texto, List<Linea> historial) {
    }

    /** El texto de la respuesta, o vacío para no contestar. */
    Optional<String> responder(Peticion p);
}
