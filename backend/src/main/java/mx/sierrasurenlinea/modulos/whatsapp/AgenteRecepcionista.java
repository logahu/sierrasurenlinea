package mx.sierrasurenlinea.modulos.whatsapp;

import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.quarkiverse.langchain4j.RegisterAiService;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * La recepcionista IA (Claude por Anthropic) con las herramientas de la agenda.
 *
 * <p>El historial de la conversación sale de la tabla wa_mensaje y va en cada mensaje (sobrevive a reinicios).
 * La memoria de LangChain4j es desechable: un id nuevo por cada mensaje, solo para los pasos de herramientas de
 * esa respuesta, y se borra al terminar ({@code ChatMemoryRemover}). Así nunca se mezclan conversaciones.
 */
@RegisterAiService(tools = HerramientasRecepcion.class, chatLanguageModelSupplier = ModeloRecepcionista.class)
@ApplicationScoped
public interface AgenteRecepcionista {

    @SystemMessage(fromResource = "recepcionista/sistema.txt")
    @UserMessage("""
            Historial reciente de este chat (del más antiguo al más nuevo):
            {historial}

            Mensaje nuevo del cliente:
            {mensaje}""")
    String responder(@MemoryId String memoria,
                     @V("negocio") String negocio,
                     @V("giro") String giro,
                     @V("trato") String trato,
                     @V("reglas") String reglas,
                     @V("direccion") String direccion,
                     @V("mapa") String mapa,
                     @V("horario") String horario,
                     @V("hoy") String hoy,
                     @V("cliente") String cliente,
                     @V("historial") String historial,
                     @V("mensaje") String mensaje);
}
