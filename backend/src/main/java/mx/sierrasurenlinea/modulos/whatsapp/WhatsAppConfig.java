package mx.sierrasurenlinea.modulos.whatsapp;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;

import java.util.Optional;

/**
 * El número de WhatsApp Business de un negocio (tabla {@code whatsapp_config}). Sin renglón, el
 * negocio no está conectado; si la recepcionista contesta lo dice el módulo en {@code negocio_modulo}.
 */
@Entity
@Table(name = "whatsapp_config")
public class WhatsAppConfig extends PanacheEntityBase {

    @Id
    @Column(name = "negocio_id")
    public Long negocioId;

    /** "Phone number ID" de Meta (solo dígitos). */
    @Column(name = "phone_number_id", nullable = false, length = 30, unique = true)
    public String phoneNumberId;

    /** El Phone number ID del negocio, o null si no está conectado. */
    public static String phoneNumberIdDe(Negocio n) {
        WhatsAppConfig c = findById(n.id);
        return c == null ? null : c.phoneNumberId;
    }

    /** El negocio conectado a ese número. */
    public static Optional<Negocio> negocioDe(String phoneNumberId) {
        return WhatsAppConfig.<WhatsAppConfig>find("phoneNumberId", phoneNumberId).firstResultOptional()
                .map(c -> Negocio.<Negocio>findById(c.negocioId));
    }

    /** Conecta el negocio a ese número; null lo desconecta. */
    @SuppressWarnings("removal")
    public static void conectar(Negocio n, String phoneNumberId) {
        WhatsAppConfig c = findById(n.id);
        if (phoneNumberId == null) {
            if (c != null) {
                c.delete();
            }
        } else if (c == null) {
            c = new WhatsAppConfig();
            c.negocioId = n.id;
            c.phoneNumberId = phoneNumberId;
            c.persist();
        } else {
            c.phoneNumberId = phoneNumberId;
        }
        n.reflejarWhatsAppHeredado(phoneNumberId);
    }
}
