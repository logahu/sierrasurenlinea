package mx.sierrasurenlinea.plataforma.comun;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** La hora del sitio: todo se calcula en hora de Miahuatlán (centro de México). */
public final class Hora {

    public static final ZoneId ZONA = ZoneId.of("America/Mexico_City");

    private static volatile Clock reloj = Clock.system(ZONA);

    private Hora() {
    }

    public static LocalDateTime ahora() {
        return LocalDateTime.now(reloj.withZone(ZONA));
    }

    public static LocalDate hoy() {
        return ahora().toLocalDate();
    }

    /** Solo para pruebas: fija la hora «de ahora» (null regresa al reloj real). */
    public static void usarReloj(Clock nuevo) {
        reloj = nuevo == null ? Clock.system(ZONA) : nuevo;
    }
}
