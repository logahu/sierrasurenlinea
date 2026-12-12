package mx.sierrasurenlinea.modulos.whatsapp;

import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import io.quarkus.runtime.LaunchMode;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.transaction.Transactional;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.util.Optional;

/**
 * Solo en modo desarrollo ({@code mvn quarkus:dev}): al arrancar conecta un negocio al número de prueba de
 * Meta y prende el bot, para no repetir el PUT cada vez (la base H2 en memoria se vacía en cada arranque).
 * Se configura con {@code %dev.sierrasur.whatsapp.desarrollo.negocio} y {@code ...phone-number-id}.
 */
@ApplicationScoped
public class ConexionDesarrollo {

    private static final Logger LOG = Logger.getLogger(ConexionDesarrollo.class);

    @ConfigProperty(name = "sierrasur.whatsapp.desarrollo.negocio")
    Optional<String> negocio;

    @ConfigProperty(name = "sierrasur.whatsapp.desarrollo.phone-number-id")
    Optional<String> phoneNumberId;

    @Transactional
    void alArrancar(@Observes StartupEvent evento) {
        if (LaunchMode.current() != LaunchMode.DEVELOPMENT || negocio.isEmpty() || phoneNumberId.isEmpty()) {
            return;
        }
        Negocio n = Negocio.<Negocio>find("slug", negocio.get()).firstResult();
        if (n == null) {
            LOG.warnf("[WhatsApp dev] No existe el negocio %s; no se conectó el número de prueba.", negocio.get());
            return;
        }
        WhatsAppConfig.conectar(n, phoneNumberId.get());
        n.cambiarModulo(Modulo.WHATSAPP, true);
        LOG.infof("[WhatsApp dev] %s conectado al número de prueba %s con el bot prendido.", n.nombre, phoneNumberId.get());
    }
}
