package mx.sierrasurenlinea.modulos.whatsapp;

import io.quarkiverse.langchain4j.ChatMemoryRemover;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import mx.sierrasurenlinea.plataforma.comun.Hora;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * La recepcionista que contesta los WhatsApp con el agente de IA ({@code sierrasur.recepcionista.modo=ia} y
 * {@code ANTHROPIC_API_KEY}). Sin llave no contesta nada, para que a un cliente real nunca le llegue un mensaje
 * de pruebas; {@link RecepcionistaEco} solo se usa con {@code modo=eco}.
 * Si la IA falla, se disculpa con el cliente y le avisa al equipo.
 */
@ApplicationScoped
public class RecepcionistaIA implements Recepcionista {

    private static final Logger LOG = Logger.getLogger(RecepcionistaIA.class);
    private static final DateTimeFormatter HOY =
            DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy, HH:mm", Locale.forLanguageTag("es-MX"));

    static final String SOLO_TEXTO = "Por ahora solo puedo leer mensajes de texto 🙂";
    static final String DISCULPA = "Perdón, tuve un problema técnico 🙏 En un momento contesta alguien del equipo.";

    /** ia: usa Claude (necesita ANTHROPIC_API_KEY); eco: siempre repite (pruebas). */
    @ConfigProperty(name = "sierrasur.recepcionista.modo", defaultValue = "ia")
    String modo;

    @ConfigProperty(name = "sierrasur.recepcionista.anthropic-api-key")
    Optional<String> llave;

    @Inject
    RecepcionistaEco eco;

    @Inject
    Instance<AgenteRecepcionista> agente;

    @Inject
    ContextoConversacion contexto;

    @Inject
    PaseAPersona pase;

    public boolean conIA() {
        return "ia".equalsIgnoreCase(modo) && llave.map(l -> !l.isBlank()).orElse(false);
    }

    @Override
    public Optional<String> responder(Peticion p) {
        if ("eco".equalsIgnoreCase(modo)) {
            return eco.responder(p);
        }
        if (!conIA()) {
            LOG.warnf("La recepcionista de %s está prendida pero falta ANTHROPIC_API_KEY; no se contesta.", p.negocioSlug());
            return Optional.empty();
        }
        if (p.texto() == null || p.texto().isBlank()) {
            return Optional.of(SOLO_TEXTO);
        }
        String historial = p.historial().isEmpty() ? "(es el primer mensaje)"
                : p.historial().stream().map(l -> l.quien() + ": " + l.texto()).collect(Collectors.joining("\n"));
        // Memoria desechable: solo para los pasos de herramientas de esta respuesta.
        String memoria = "wa-" + p.conversacionId() + "-" + UUID.randomUUID();
        AgenteRecepcionista ia = agente.get();
        try {
            String r = contexto.con(new ContextoConversacion.Datos(p.conversacionId(), p.negocioSlug(), p.telefono()),
                    () -> ia.responder(memoria, p.negocioNombre(),
                            valor(p.estilo().giro(), "no está registrado"),
                            p.estilo().deUsted() ? "de usted, amable y respetuosa" : "de tú, cálida y cercana",
                            valor(p.estilo().reglas(), "(ninguna)"),
                            valor(p.negocioDireccion(), "no está registrada"),
                            valor(p.negocioMapa(), "no está registrada"),
                            valor(p.negocioHorario(), "consulta los horarios disponibles"),
                            HOY.format(Hora.ahora()),
                            valor(p.nombrePerfil(), "desconocido"),
                            historial, p.texto()));
            return Optional.ofNullable(r).map(String::strip).filter(t -> !t.isEmpty());
        } catch (RuntimeException e) {
            LOG.errorf(e, "La recepcionista IA falló en la conversación %d", p.conversacionId());
            pase.porFalla(p.conversacionId());
            return Optional.of(DISCULPA);
        } finally {
            ChatMemoryRemover.remove(ia, memoria);
        }
    }

    private static String valor(String v, String siFalta) {
        return v == null || v.isBlank() ? siFalta : v;
    }
}
