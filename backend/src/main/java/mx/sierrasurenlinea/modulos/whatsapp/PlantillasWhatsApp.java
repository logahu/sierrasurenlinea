package mx.sierrasurenlinea.modulos.whatsapp;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import mx.sierrasurenlinea.plataforma.avisos.MensajesPorWhatsApp;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.util.List;

/** Plantillas desde el número de WhatsApp Business del negocio (el que usa la recepcionista). */
@ApplicationScoped
public class PlantillasWhatsApp implements MensajesPorWhatsApp {

    private static final Logger LOG = Logger.getLogger(PlantillasWhatsApp.class);

    @ConfigProperty(name = "sierrasur.whatsapp.idioma-plantillas", defaultValue = "es_MX")
    String idioma;

    @Inject
    WhatsAppCliente cliente;

    @Override
    public boolean plantilla(Negocio n, String telefono, String plantilla, List<String> parametros, List<String> botones) {
        String numero = WhatsAppConfig.phoneNumberIdDe(n);
        String tel = Cliente.normalizarTelefono(telefono);
        if (numero == null || tel == null) {
            return false;
        }
        try {
            cliente.enviarPlantilla(numero, "52" + tel, plantilla, idioma, parametros, botones);
            return true;
        } catch (WhatsAppCliente.ErrorWhatsApp e) {
            LOG.warnf("No se pudo enviar la plantilla %s de %s: %d %s", plantilla, n.slug, e.codigo, e.getMessage());
            return false;
        }
    }
}
