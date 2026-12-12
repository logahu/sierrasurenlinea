package mx.sierrasurenlinea.modulos.agenda;

import java.time.Clock;
import java.time.LocalDateTime;

/** Para pruebas de otros paquetes: fija la hora de la agenda (Miahuatlán) y la regresa al reloj real. */
public final class RelojAgenda {

    private RelojAgenda() {
    }

    public static void fijar(LocalDateTime cuando) {
        mx.sierrasurenlinea.plataforma.comun.Hora.usarReloj(Clock.fixed(cuando.atZone(Agenda.ZONA).toInstant(), Agenda.ZONA));
    }

    public static void real() {
        mx.sierrasurenlinea.plataforma.comun.Hora.usarReloj(null);
    }
}
