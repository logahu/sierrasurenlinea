package mx.sierrasurenlinea.modulos.whatsapp;

import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import mx.sierrasurenlinea.plataforma.avisos.Notificador;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;

/**
 * Cuando la recepcionista le dice a un cliente que lo atenderá una persona, aquí se le avisa al equipo del
 * negocio (push a los encargados y a los administradores) y queda en la bitácora por si nadie tiene avisos.
 */
@ApplicationScoped
public class PaseAPersona {

    static final int MAX_MOTIVO = 200;
    /** Como queda en la bitácora ({@link DatosWhatsAppCliente} la busca al borrar una cuenta). */
    static final String ACCION = "Un cliente de WhatsApp espera que le conteste una persona";

    @ConfigProperty(name = "sierrasur.whatsapp.pausa-humano-horas", defaultValue = "12")
    int pausaHumanoHoras;

    @Inject
    Notificador notificador;

    /** Pausa el bot en esa conversación y avisa al equipo. False si la conversación no existe. */
    public boolean pasar(Long conversacionId, String motivo) {
        return avisar(conversacionId, motivo, true);
    }

    /** La recepcionista falló y se disculpó: avisa al equipo, pero el bot sigue prendido para el próximo mensaje. */
    public void porFalla(Long conversacionId) {
        avisar(conversacionId, "La recepcionista tuvo un problema técnico y no pudo contestarle.", false);
    }

    private boolean avisar(Long conversacionId, String motivo, boolean pausar) {
        if (conversacionId == null) {
            return false;
        }
        String porque = recortar(motivo);
        record Aviso(Long negocioId, String titulo, String cuerpo) {
        }
        Aviso a = QuarkusTransaction.requiringNew().call(() -> {
            WaConversacion c = WaConversacion.findById(conversacionId);
            if (c == null) {
                return null;
            }
            Instant ahora = Instant.now();
            if (pausar) {
                c.humanoHasta = ahora.plus(Duration.ofHours(pausaHumanoHoras));
                c.actualizado = ahora;
            }
            Negocio n = c.negocio;
            String quien = c.nombrePerfil == null || c.nombrePerfil.isBlank() ? "Un cliente" : c.nombrePerfil.trim();
            String telefono = c.telefono == null ? c.waId : c.telefono;
            Bitacora.delSistema(n, Bitacora.NEGOCIO, n.id, ACCION,
                    quien + " (" + telefono + "): " + porque);
            return new Aviso(n.id, n.nombre + ": te esperan en WhatsApp",
                    quien + " (" + telefono + "): " + porque + " Contéstale desde el WhatsApp del negocio.");
        });
        if (a == null) {
            return false;
        }
        // Aparte: el cliente no espera a que salgan los avisos.
        CompletableFuture.runAsync(() -> notificador.avisoAlEquipo(a.negocioId(), a.titulo(), a.cuerpo(),
                "whatsapp-" + conversacionId, "/admin/inicio"));
        return true;
    }

    static String recortar(String motivo) {
        String m = motivo == null ? "" : motivo.strip().replaceAll("\\s+", " ");
        if (m.isEmpty()) {
            return "Pidió hablar con una persona.";
        }
        if (m.length() > MAX_MOTIVO) {
            m = m.substring(0, MAX_MOTIVO - 1).strip() + "…";
        }
        return m.matches(".*[.!?…]$") ? m : m + ".";
    }
}
