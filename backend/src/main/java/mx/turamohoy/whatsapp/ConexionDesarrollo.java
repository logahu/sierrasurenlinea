package mx.turamohoy.whatsapp;

import io.quarkus.runtime.LaunchMode;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.transaction.Transactional;
import mx.turamohoy.admin.Contrasenas;
import mx.turamohoy.admin.Rol;
import mx.turamohoy.admin.Usuario;
import mx.turamohoy.catalogo.model.Negocio;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.util.Optional;

/**
 * Solo en modo desarrollo ({@code mvn quarkus:dev}): al arrancar conecta un negocio al número de prueba de
 * Meta y prende el bot, para no repetir el PUT cada vez (la base H2 en memoria se vacía en cada arranque).
 * Si el negocio tiene agenda y ningún empleado, da de alta dos de prueba para que haya horarios, y una encargada
 * de prueba si no tiene encargado.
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
        n.waPhoneNumberId = phoneNumberId.get();
        n.botActivo = true;
        LOG.infof("[WhatsApp dev] %s conectado al número de prueba %s con el bot prendido.", n.nombre, n.waPhoneNumberId);
        // Las migraciones no traen empleados: sin quién atienda, la agenda nunca tiene horarios.
        if (n.agendaActiva && Usuario.count("negocio = ?1 and rol = ?2 and activo = true", n, Rol.EMPLEADO) == 0) {
            empleada(n, "Ana (prueba)", "9510000101", "Cortes y peinados");
            empleada(n, "Beto (prueba)", "9510000102", "Barba y cortes");
            LOG.infof("[WhatsApp dev] %s: se dieron de alta Ana y Beto (prueba) para que la agenda tenga horarios. "
                    + "Entran al panel con su teléfono y la contraseña empleado-local-123.", n.nombre);
        }
        if (Usuario.count("negocio = ?1 and rol = ?2 and activo = true", n, Rol.ENCARGADO) == 0) {
            Usuario e = new Usuario();
            e.nombre = "Encargada Melgarejo (prueba)";
            e.correo = "encargado@melgarejo.local";
            e.telefono = "9510000100";
            e.rol = Rol.ENCARGADO;
            e.negocio = n;
            e.contrasenaHash = Contrasenas.cifrar("encargado-local-123");
            e.persist();
            LOG.infof("[WhatsApp dev] %s: encargada de prueba encargado@melgarejo.local / encargado-local-123.", n.nombre);
        }
    }

    private static void empleada(Negocio n, String nombre, String telefono, String especialidades) {
        Usuario u = new Usuario();
        u.nombre = nombre;
        u.telefono = telefono;
        u.rol = Rol.EMPLEADO;
        u.negocio = n;
        u.especialidades = especialidades;
        u.contrasenaHash = Contrasenas.cifrar("empleado-local-123");
        u.persist();
    }
}
