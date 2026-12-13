package mx.sierrasurenlinea.plataforma.avisos;

import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;

import java.util.Optional;

/**
 * Lo que el cliente contesta con un botón de una plantilla de WhatsApp. Lo implementa el módulo que
 * envió la plantilla (sus payloads empiezan con su propio prefijo, p. ej. {@code CITA:}); el módulo de
 * WhatsApp solo entrega el botón y manda la respuesta.
 */
public interface BotonesDelCliente {

    /**
     * Corre dentro de la transacción de quien llama.
     *
     * @param telefono del cliente, como llega de WhatsApp
     * @return el texto para contestarle, o vacío si el botón no es de este módulo
     */
    Optional<String> responder(Negocio n, String telefono, String payload);
}
