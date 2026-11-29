package mx.turamohoy.whatsapp;

import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;

/** Contesta repitiendo el mensaje: para las pruebas y cuando la IA no está configurada. */
@ApplicationScoped
public class RecepcionistaEco {

    public Optional<String> responder(Recepcionista.Peticion p) {
        String saludo = p.nombrePerfil() == null || p.nombrePerfil().isBlank() ? "Hola" : "Hola, " + p.nombrePerfil();
        String recibido = p.texto() == null || p.texto().isBlank() ? "un mensaje de tipo " + p.tipo() : "«" + p.texto() + "»";
        return Optional.of(saludo + " 👋 Soy la recepcionista de " + p.negocioNombre()
                + " (en pruebas). Recibí " + recibido + ".");
    }
}
