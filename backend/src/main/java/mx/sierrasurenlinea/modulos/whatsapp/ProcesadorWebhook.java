package mx.sierrasurenlinea.modulos.whatsapp;

import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import com.fasterxml.jackson.databind.JsonNode;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import mx.sierrasurenlinea.plataforma.avisos.BotonesDelCliente;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Lo que hace el sistema con cada aviso (webhook) de Meta:
 * <ul>
 *   <li>{@code messages} → mensajes de clientes: se guardan (sin duplicar) y se pasan a la recepcionista;
 *       y estados de los mensajes enviados (entregado, leído, fallido).</li>
 *   <li>{@code smb_message_echoes} → lo que escribió alguien del negocio en la app WhatsApp Business
 *       (coexistencia): se guarda y el bot se pausa en esa conversación.</li>
 * </ul>
 * El negocio se reconoce por {@code metadata.phone_number_id}; si no es de ningún negocio, se ignora.
 */
@ApplicationScoped
public class ProcesadorWebhook {

    private static final Logger LOG = Logger.getLogger(ProcesadorWebhook.class);

    /** Orden de los estados: uno que llega tarde (entregado después de leído) no regresa el estado. */
    private static final Map<String, Integer> RANGO = Map.of(
            WaMensaje.ENVIADO, 1, WaMensaje.ENTREGADO, 2, WaMensaje.LEIDO, 3, WaMensaje.FALLIDO, 4);

    @ConfigProperty(name = "sierrasur.whatsapp.pausa-humano-horas", defaultValue = "12")
    int pausaHumanoHoras;

    @Inject
    Recepcionista recepcionista;

    @Inject
    WhatsAppCliente cliente;

    /** Los módulos que contestan los botones de sus plantillas (p. ej. agenda: el recordatorio de la cita). */
    @Inject
    @io.quarkus.arc.All
    List<BotonesDelCliente> botones;

    /** Guarda lo que trae el aviso y devuelve los ids de los mensajes que la recepcionista debe contestar. */
    public List<Long> registrar(JsonNode raiz) {
        return QuarkusTransaction.requiringNew().call(() -> {
            List<Long> porContestar = new ArrayList<>();
            Instant ahora = Instant.now();
            for (JsonNode entrada : raiz.path("entry")) {
                for (JsonNode cambio : entrada.path("changes")) {
                    JsonNode valor = cambio.path("value");
                    String phoneNumberId = valor.path("metadata").path("phone_number_id").asText("");
                    Negocio n = phoneNumberId.isEmpty() ? null
                            : WhatsAppConfig.negocioDe(phoneNumberId).orElse(null);
                    if (n == null) {
                        LOG.warnf("Aviso de WhatsApp para un número sin negocio (%s); se ignora.", phoneNumberId);
                        continue;
                    }
                    switch (cambio.path("field").asText()) {
                        case "messages" -> {
                            mensajesEntrantes(n, valor, ahora, porContestar);
                            estados(valor);
                        }
                        case "smb_message_echoes" -> ecosDelNegocio(n, valor, ahora);
                        default -> LOG.debugf("Aviso de WhatsApp sin manejar: %s", cambio.path("field").asText());
                    }
                }
            }
            return porContestar;
        });
    }

    private void mensajesEntrantes(Negocio n, JsonNode valor, Instant ahora, List<Long> porContestar) {
        Map<String, JsonNode> contactos = new HashMap<>();
        for (JsonNode c : valor.path("contacts")) {
            contactos.put(c.path("wa_id").asText(), c);
        }
        for (JsonNode m : valor.path("messages")) {
            String wamid = m.path("id").asText(null);
            String waId = m.path("from").asText("");
            if (waId.isEmpty() || WaMensaje.existe(wamid)) {
                continue; // reintento de Meta: ya lo teníamos
            }
            WaConversacion c = WaConversacion.obtener(n, waId, ahora);
            JsonNode contacto = contactos.get(waId);
            if (contacto != null) {
                String nombre = contacto.path("profile").path("name").asText("");
                if (!nombre.isBlank()) {
                    c.nombrePerfil = nombre.substring(0, Math.min(120, nombre.length()));
                }
                String userId = contacto.path("user_id").asText("");
                if (!userId.isBlank()) {
                    c.userId = userId.substring(0, Math.min(60, userId.length()));
                }
            }
            c.ultimoEntrante = ahora;
            c.actualizado = ahora;
            WaMensaje nuevo = WaMensaje.nuevo(c, WaMensaje.ENTRANTE, wamid, m.path("type").asText(), textoDe(m), ahora);
            nuevo.payload = payloadDe(m);
            // Los botones de una plantilla (p. ej. confirmar la cita) se atienden aunque la recepcionista
            // esté apagada o alguien del negocio haya tomado la conversación.
            if (nuevo.payload != null || (n.tieneModulo(Modulo.WHATSAPP) && !c.atiendeHumano(ahora))) {
                porContestar.add(nuevo.id);
            }
        }
    }

    /** Estados de lo que enviamos: sent, delivered, read, failed. */
    private void estados(JsonNode valor) {
        for (JsonNode s : valor.path("statuses")) {
            WaMensaje m = WaMensaje.porWamid(s.path("id").asText(null));
            if (m == null) {
                continue;
            }
            String estado = switch (s.path("status").asText()) {
                case "sent" -> WaMensaje.ENVIADO;
                case "delivered" -> WaMensaje.ENTREGADO;
                case "read" -> WaMensaje.LEIDO;
                case "failed" -> WaMensaje.FALLIDO;
                default -> null;
            };
            if (estado == null || RANGO.get(estado) <= RANGO.getOrDefault(m.estado, 0)) {
                continue;
            }
            m.estado = estado;
            if (WaMensaje.FALLIDO.equals(estado)) {
                JsonNode e = s.path("errors").path(0);
                String error = e.path("code").asText("") + " " + e.path("title").asText("");
                m.error = error.trim().substring(0, Math.min(300, error.trim().length()));
            }
        }
    }

    /** Lo que escribió alguien del negocio desde la app: se guarda y el bot se pausa en esa conversación. */
    private void ecosDelNegocio(Negocio n, JsonNode valor, Instant ahora) {
        for (JsonNode m : valor.path("message_echoes")) {
            String wamid = m.path("id").asText(null);
            String waId = m.path("to").asText("");
            if (waId.isEmpty() || WaMensaje.existe(wamid)) {
                continue;
            }
            WaConversacion c = WaConversacion.obtener(n, waId, ahora);
            c.humanoHasta = ahora.plus(Duration.ofHours(pausaHumanoHoras));
            c.actualizado = ahora;
            WaMensaje.nuevo(c, WaMensaje.NEGOCIO, wamid, m.path("type").asText(), textoDe(m), ahora);
        }
    }

    /** «Calle 5 de Mayo 12, col. Centro (frente al parque)»; null si no tiene dirección. */
    static String direccion(Negocio n) {
        if (n.direccion == null || n.direccion.isBlank()) {
            return null;
        }
        String d = n.direccion.trim();
        if (n.colonia != null && !n.colonia.isBlank() && !d.toLowerCase().contains(n.colonia.trim().toLowerCase())) {
            d += ", col. " + n.colonia.trim();
        }
        if (n.referencias != null && !n.referencias.isBlank()) {
            d += " (" + n.referencias.trim() + ")";
        }
        return d;
    }

    /** Su perfil de Google Maps; si no tiene, un enlace al pin del mapa; null si no hay ninguno. */
    static String mapa(Negocio n) {
        if (n.googleMapsUrl != null && !n.googleMapsUrl.isBlank()) {
            return n.googleMapsUrl.trim();
        }
        if (n.lat != null && n.lng != null) {
            return "https://www.google.com/maps/search/?api=1&query=" + n.lat.toPlainString() + "," + n.lng.toPlainString();
        }
        return null;
    }

    private static String quien(String direccion) {
        return switch (direccion) {
            case WaMensaje.ENTRANTE -> "Cliente";
            case WaMensaje.SALIENTE -> "Recepcionista (tú)";
            default -> "Equipo del negocio";
        };
    }

    /** El texto legible de un mensaje: texto, botón o lista elegidos; null en fotos, audios, etc. */
    static String textoDe(JsonNode m) {
        return switch (m.path("type").asText()) {
            case "text" -> m.path("text").path("body").asText(null);
            case "button" -> m.path("button").path("text").asText(null);
            case "interactive" -> {
                JsonNode i = m.path("interactive");
                JsonNode r = i.has("button_reply") ? i.path("button_reply") : i.path("list_reply");
                yield r.path("title").asText(null);
            }
            default -> {
                String caption = m.path(m.path("type").asText()).path("caption").asText("");
                yield caption.isBlank() ? null : caption;
            }
        };
    }

    /** El payload del botón de una plantilla que tocó el cliente; null si no es eso. */
    static String payloadDe(JsonNode m) {
        if (!"button".equals(m.path("type").asText())) {
            return null;
        }
        String p = m.path("button").path("payload").asText("");
        return p.isBlank() ? null : p.substring(0, Math.min(200, p.length()));
    }

    /** Mensajes anteriores que ve la recepcionista para tener contexto. */
    static final int HISTORIAL = 16;

    /** Lo que se va a enviar. */
    private record Respuesta(Long conversacionId, String phoneNumberId, String para, String texto) {
    }

    /** Lo cargado en la transacción corta: una respuesta ya lista (un botón) o lo que contestará la recepcionista. */
    private record Pendiente(Respuesta lista, Recepcionista.Peticion peticion, String phoneNumberId, String para) {
    }

    /**
     * Pide la respuesta a la recepcionista y la envía. Revisa otra vez que el bot siga prendido, que nadie
     * del negocio haya tomado la conversación y que la ventana de 24 h siga abierta. La recepcionista (que
     * puede tardar varios segundos con la IA) se llama fuera de la transacción.
     */
    public void atender(Long mensajeId) {
        Pendiente p = QuarkusTransaction.requiringNew().call(() -> preparar(mensajeId, Instant.now()));
        if (p == null) {
            return;
        }
        if (p.lista() != null) {
            enviar(p.lista());
            return;
        }
        String texto = recepcionista.responder(p.peticion()).filter(t -> !t.isBlank()).orElse(null);
        if (texto == null) {
            return;
        }
        // Si mientras la recepcionista pensaba alguien del negocio contestó desde la app, no se le encima.
        // (Si fue la propia IA la que pasó la conversación a una persona, su despedida sí se envía.)
        Long conversacionId = p.peticion().conversacionId();
        boolean contestoElNegocio = QuarkusTransaction.requiringNew().call(() -> WaMensaje.count(
                "conversacion.id = ?1 and id > ?2 and direccion = ?3", conversacionId, mensajeId, WaMensaje.NEGOCIO) > 0);
        if (!contestoElNegocio) {
            enviar(new Respuesta(conversacionId, p.phoneNumberId(), p.para(), texto));
        }
    }

    private Pendiente preparar(Long mensajeId, Instant ahora) {
        WaMensaje m = WaMensaje.findById(mensajeId);
        if (m == null) {
            return null;
        }
        WaConversacion c = m.conversacion;
        Negocio n = c.negocio;
        String numero = WhatsAppConfig.phoneNumberIdDe(n);
        if (numero != null && m.payload != null && c.ventanaAbierta(ahora)) {
            for (BotonesDelCliente b : botones) {
                Optional<String> texto = b.responder(n, c.destino(), m.payload);
                if (texto.isPresent()) {
                    return texto.filter(t -> !t.isBlank())
                            .map(t -> new Pendiente(new Respuesta(c.id, numero, c.destino(), t), null, null, null)).orElse(null);
                }
            }
        }
        if (!n.tieneModulo(Modulo.WHATSAPP) || numero == null || c.atiendeHumano(ahora) || !c.ventanaAbierta(ahora)) {
            return null;
        }
        List<WaMensaje> anteriores = WaMensaje.<WaMensaje>find("conversacion = ?1 and id < ?2 order by id desc", c, m.id)
                .page(0, HISTORIAL).list();
        List<Recepcionista.Linea> historial = new ArrayList<>();
        for (int i = anteriores.size() - 1; i >= 0; i--) {
            WaMensaje a = anteriores.get(i);
            historial.add(new Recepcionista.Linea(quien(a.direccion), a.texto == null ? "[" + a.tipo + "]" : a.texto));
        }
        RecepcionistaConfig config = RecepcionistaConfig.de(n);
        Recepcionista.Estilo estilo = new Recepcionista.Estilo(n.giro == null ? null : n.giro.nombre,
                RecepcionistaConfig.USTED.equals(config.trato), config.reglas);
        return new Pendiente(null, new Recepcionista.Peticion(c.id, estilo, n.slug, n.nombre, direccion(n), mapa(n), n.horario,
                c.telefono, c.nombrePerfil, m.tipo, m.texto, historial), numero, c.destino());
    }

    private void enviar(Respuesta r) {
        String wamid = null;
        String error = null;
        try {
            wamid = cliente.enviarTexto(r.phoneNumberId(), r.para(), r.texto());
        } catch (WhatsAppCliente.ErrorWhatsApp e) {
            error = (e.codigo + " " + e.getMessage()).trim();
            LOG.warnf("No se pudo contestar por WhatsApp (conversación %d): %s", r.conversacionId(), error);
        }
        String id = wamid;
        String falla = error;
        QuarkusTransaction.requiringNew().run(() -> {
            WaConversacion c = WaConversacion.findById(r.conversacionId());
            WaMensaje s = WaMensaje.nuevo(c, WaMensaje.SALIENTE, id, "text", r.texto(), Instant.now());
            s.estado = falla == null ? WaMensaje.ENVIADO : WaMensaje.FALLIDO;
            s.error = falla == null ? null : falla.substring(0, Math.min(300, falla.length()));
            c.actualizado = s.creado;
        });
    }
}
