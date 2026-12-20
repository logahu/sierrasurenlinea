package mx.sierrasurenlinea.plataforma.seguridad;

import jakarta.inject.Singleton;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.comun.LimiteVentana;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Duration;

/**
 * Frenos por IP para crear cuenta e iniciar sesión (equipo y clientes). El bloqueo por cuenta
 * no basta: se podrían probar contraseñas contra muchos teléfonos, y cada intento calcula bcrypt
 * (lento a propósito), así que muchas peticiones seguidas saturarían el servidor.
 */
// Singleton (sin proxy): las pruebas leen sus campos directamente.
@Singleton
public class LimitesAcceso {

    public final LimiteVentana registro;
    public final LimiteVentana entrar;

    public LimitesAcceso(
            @ConfigProperty(name = "sierrasur.acceso.registros-por-hora", defaultValue = "5") int registrosPorHora,
            @ConfigProperty(name = "sierrasur.acceso.entradas-por-10-min", defaultValue = "20") int entradas) {
        this.registro = new LimiteVentana(registrosPorHora, Duration.ofHours(1));
        this.entrar = new LimiteVentana(entradas, Duration.ofMinutes(10));
    }

    public void revisarRegistro(String ip) {
        if (!registro.permitir(ip)) {
            throw Errores.de(429, "Se crearon muchas cuentas desde tu conexión. Vuelve a intentar en una hora.");
        }
    }

    public void revisarEntrada(String ip) {
        if (!entrar.permitir(ip)) {
            throw Errores.de(429, "Demasiados intentos desde tu conexión. Vuelve a intentar en unos minutos.");
        }
    }
}
