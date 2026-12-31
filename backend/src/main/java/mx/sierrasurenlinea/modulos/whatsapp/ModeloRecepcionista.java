package mx.sierrasurenlinea.modulos.whatsapp;

import dev.langchain4j.model.anthropic.AnthropicChatModel;
import dev.langchain4j.model.chat.ChatModel;
import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.config.ConfigProvider;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * El modelo de Claude de la recepcionista, construido a mano y <b>sin temperature ni top_p</b>: Claude Haiku 5.5
 * rechaza esos parámetros ("temperature is deprecated for this model") y la extensión de Quarkus los manda por
 * defecto (0.7 y 1.0). Se configura con sierrasur.recepcionista.modelo, .max-tokens y .anthropic-api-key
 * ({@code .url} solo en las pruebas, para no llamar a Anthropic).
 */
public class ModeloRecepcionista implements Supplier<ChatModel> {

    private static volatile ChatModel modelo;

    @Override
    public ChatModel get() {
        ChatModel m = modelo;
        if (m == null) {
            synchronized (ModeloRecepcionista.class) {
                if (modelo == null) {
                    modelo = construir(ConfigProvider.getConfig());
                }
                m = modelo;
            }
        }
        return m;
    }

    static ChatModel construir(Config c) {
        String llave = c.getOptionalValue("sierrasur.recepcionista.anthropic-api-key", String.class)
                .filter(v -> !v.isBlank()).orElse("sin-configurar");
        var b = AnthropicChatModel.builder();
        c.getOptionalValue("sierrasur.recepcionista.url", String.class).filter(v -> !v.isBlank()).ifPresent(b::baseUrl);
        return b
                .apiKey(llave)
                .modelName(c.getOptionalValue("sierrasur.recepcionista.modelo", String.class).orElse("claude-haiku-5-5"))
                .maxTokens(c.getOptionalValue("sierrasur.recepcionista.max-tokens", Integer.class).orElse(700))
                .timeout(Duration.ofSeconds(c.getOptionalValue("sierrasur.recepcionista.timeout-segundos", Integer.class).orElse(60)))
                .logRequests(false)
                .logResponses(false)
                .build();
    }
}
