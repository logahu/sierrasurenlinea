package mx.sierrasurenlinea.plataforma.ordenes;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Apartar la hora de una cita al registrar un pedido en modo CITA. Lo implementa el módulo de
 * agenda; sin él, {@link SinAgenda} rechaza las citas.
 */
public interface ReservaDeCita {

    /**
     * Aparta los bloques que ocupan las líneas del pedido a partir de esa fecha y hora (con esa
     * persona, o cualquiera libre si es null). Lanza un error con mensaje si no se puede.
     */
    void apartar(Pedido p, LocalDate fecha, LocalTime hora, Long empleadoId, List<PedidoLinea> lineas);

    /** Si la excepción viene de que otro apartó el mismo horario al mismo tiempo. */
    boolean esChoque(Throwable e);
}
