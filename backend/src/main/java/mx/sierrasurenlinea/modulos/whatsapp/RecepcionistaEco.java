package mx.sierrasurenlinea.modulos.whatsapp;

import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;

/** Contesta repitiendo el mensaje: solo con {@code sierrasur.recepcionista.modo=eco} (pruebas). */
@ApplicationScoped
public class RecepcionistaEco {

    public Optional<String> responder(Recepcionista.Peticion p) {
        String saludo = p.nombrePerfil() == null || p.nombrePerfil().isBlank() ? "Hola" : "Hola, " + p.nombrePerfil();
        String recibido = p.texto() == null || p.texto().isBlank() ? "un mensaje de tipo " + p.tipo() : "«" + p.texto() + "»";
        return Optional.of(saludo + " 👋 Soy la recepcionista de " + p.negocioNombre()
                + " (en pruebas). Recibí " + recibido + ".");
    }
}
