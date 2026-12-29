package mx.sierrasurenlinea.modulos.whatsapp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import io.quarkus.arc.ClientProxy;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusMock;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import mx.sierrasurenlinea.plataforma.avisos.Notificador;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** El agente completo contra un Anthropic de mentira: prompt, herramientas, fallas y sin llave. */
@QuarkusTest
class RecepcionistaIATest {

    private static final String SLUG = "estudio-melgarejo";
    private static final Recepcionista.Estilo ESTILO = new Recepcionista.Estilo("Belleza", false, null);

    @Inject
    RecepcionistaIA bean;

    private RecepcionistaIA ia;
    private String modo;
    private Optional<String> llave;
    private HttpServer anthropic;
    private final ObjectMapper json = new ObjectMapper();
    private final List<JsonNode> recibidas = new CopyOnWriteArrayList<>();
    private final BlockingQueue<String> respuestas = new LinkedBlockingQueue<>();
    private final BlockingQueue<String> avisos = new LinkedBlockingQueue<>();

    @BeforeEach
    void preparar() throws Exception {
        ia = ClientProxy.unwrap(bean);
        modo = ia.modo;
        llave = ia.llave;
        ia.modo = "ia";
        ia.llave = Optional.of("llave-de-prueba");
        anthropic = HttpServer.create(new InetSocketAddress("localhost", 18089), 0);
        anthropic.createContext("/v1/messages", x -> {
            recibidas.add(json.readTree(x.getRequestBody().readAllBytes()));
            String r = respuestas.poll();
            byte[] cuerpo = (r == null ? "{\"type\":\"error\",\"error\":{\"type\":\"invalid_request_error\",\"message\":\"falla de prueba\"}}" : r)
                    .getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().add("Content-Type", "application/json");
            x.sendResponseHeaders(r == null ? 400 : 200, cuerpo.length);
            x.getResponseBody().write(cuerpo);
            x.close();
        });
        anthropic.start();
        QuarkusMock.installMockForType(new Notificador() {
            @Override
            public void avisoAlEquipo(Long negocioId, String titulo, String cuerpo, String etiqueta, String url) {
                avisos.add(cuerpo);
            }
        }, Notificador.class);
    }

    @AfterEach
    void limpiar() {
        anthropic.stop(0);
        ia.modo = modo;
        ia.llave = llave;
    }

    private static String respuesta(String contenido, String motivo) {
        return """
                {"id":"msg_1","type":"message","role":"assistant","model":"claude-haiku-5-5","content":[%s],
                 "stop_reason":"%s","stop_sequence":null,"usage":{"input_tokens":10,"output_tokens":5}}
                """.formatted(contenido, motivo);
    }

    private static Recepcionista.Peticion peticion(String slug, String nombre, Long conversacion, String texto) {
        return new Recepcionista.Peticion(conversacion, ESTILO, slug, nombre, "5 de Mayo 12", null, "Lun a sáb 10 a 19",
                Clientes.telefonoNuevo(), "Lucía", "text", texto, List.of(new Recepcionista.Linea("Cliente", "Hola")));
    }

    private static Long conversacion() {
        return QuarkusTransaction.requiringNew().call(() -> WaConversacion.obtener(
                Negocio.find("slug", SLUG).firstResult(), "521" + Clientes.telefonoNuevo(), Instant.now()).id);
    }

    @Test
    void usaLasHerramientasDelNegocioDeLaConversacion() {
        respuestas.add(respuesta("{\"type\":\"tool_use\",\"id\":\"toolu_1\",\"name\":\"servicios\",\"input\":{}}", "tool_use"));
        respuestas.add(respuesta("{\"type\":\"text\",\"text\":\"Claro, ¿qué servicio te interesa?\"}", "end_turn"));

        assertEquals(Optional.of("Claro, ¿qué servicio te interesa?"),
                bean.responder(peticion(SLUG, "Estudio Melgarejo", null, "¿Qué servicios tienen?")));

        assertEquals(2, recibidas.size());
        JsonNode primera = recibidas.get(0);
        assertEquals("claude-haiku-5-5", primera.path("model").asText());
        assertFalse(primera.has("temperature"), "Claude Haiku 5.5 rechaza temperature");
        assertEquals(8, primera.path("tools").size());
        String prompt = primera.path("system").toString();
        assertTrue(prompt.contains("recepcionista virtual de Estudio Melgarejo") && prompt.contains("5 de Mayo 12"), prompt);
        assertFalse(prompt.contains("{"  + "negocio}") || prompt.contains("salón de belleza"), prompt);
        assertTrue(prompt.contains("de tú, cálida y cercana") && prompt.contains("(ninguna)"), prompt);
        // El resultado de la herramienta trae los servicios reales de ese negocio.
        String segunda = recibidas.get(1).path("messages").toString();
        assertTrue(segunda.contains("tool_result") && segunda.contains("- id "), segunda);
    }

    @Test
    void cadaNegocioRecibeSuNombreYSinAgendaLaHerramientaLoDice() {
        respuestas.add(respuesta("{\"type\":\"tool_use\",\"id\":\"toolu_2\",\"name\":\"servicios\",\"input\":{}}", "tool_use"));
        respuestas.add(respuesta("{\"type\":\"text\",\"text\":\"Te paso con el equipo.\"}", "end_turn"));
        bean.responder(peticion("turamohoy", "TuRamoHoy", null, "Quiero un ramo"));
        String prompt = recibidas.get(0).path("system").toString();
        assertTrue(prompt.contains("recepcionista virtual de TuRamoHoy") && !prompt.contains("Melgarejo"), prompt);
        assertTrue(recibidas.get(1).path("messages").toString().contains("no tiene agenda en línea"));
    }

    @Test
    void elTratoYLasReglasDelNegocioLleganAlPromptTalCual() {
        respuestas.add(respuesta("{\"type\":\"text\",\"text\":\"Con gusto.\"}", "end_turn"));
        String reglas = "Si duele mucho, ofrece el primer horario.\n- Pagos: \"efectivo\" & {tarjeta}";
        bean.responder(new Recepcionista.Peticion(null, new Recepcionista.Estilo("Dentistas", true, reglas), "consultorio",
                "Consultorio X", null, null, null, Clientes.telefonoNuevo(), null, "text", "Hola", List.of()));
        JsonNode sistema = recibidas.get(0).path("system");
        String prompt = sistema.isArray() ? sistema.path(0).path("text").asText() : sistema.asText();
        assertTrue(prompt.contains("de usted, amable y respetuosa") && prompt.contains("- Giro: Dentistas"), prompt);
        assertTrue(prompt.contains(reglas), prompt);
    }

    @Test
    void siLaIAFallaSeDisculpaYAvisaAlEquipoSinApagarElBot() throws InterruptedException {
        Long id = conversacion();
        assertEquals(Optional.of(RecepcionistaIA.DISCULPA), bean.responder(peticion(SLUG, "Estudio Melgarejo", id, "Hola")));
        String aviso = avisos.poll(5, TimeUnit.SECONDS);
        assertNotNull(aviso, "Se le promete al cliente que alguien contestará: el equipo tiene que enterarse");
        assertTrue(aviso.contains("problema técnico"), aviso);
        QuarkusTransaction.requiringNew().run(() ->
                assertFalse(WaConversacion.<WaConversacion>findById(id).atiendeHumano(Instant.now())));
    }

    @Test
    void sinLlaveNoContestaNiMandaMensajesDePrueba() {
        ia.llave = Optional.empty();
        assertEquals(Optional.empty(), bean.responder(peticion(SLUG, "Estudio Melgarejo", null, "Hola")));
        assertTrue(recibidas.isEmpty());
    }
}
