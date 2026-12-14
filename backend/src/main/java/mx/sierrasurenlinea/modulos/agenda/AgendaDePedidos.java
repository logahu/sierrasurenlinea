package mx.sierrasurenlinea.modulos.agenda;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;
import mx.sierrasurenlinea.plataforma.ordenes.PedidoCambioDeEstado;
import mx.sierrasurenlinea.plataforma.ordenes.PedidoLinea;
import mx.sierrasurenlinea.plataforma.ordenes.ReservaDeCita;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** La agenda vista desde los pedidos: aparta la hora al pedir una cita y la libera al cancelarla. */
@ApplicationScoped
public class AgendaDePedidos implements ReservaDeCita {

    @Override
    public void apartar(Pedido p, LocalDate fecha, LocalTime hora, Long empleadoId, List<PedidoLinea> lineas) {
        // Cada servicio ocupa sus bloques de la agenda (1 por defecto).
        Agenda.apartar(p, fecha, hora, empleadoId, Agenda.bloquesDe(lineas, AgendaConfig.de(p.negocio).minutosCita));
        CitaBloque.flush();
    }

    @Override
    public boolean esChoque(Throwable e) {
        return Agenda.esChoque(e);
    }

    /** Al cancelar una cita (desde el panel, por vencer su anticipo o por WhatsApp), la hora vuelve a quedar libre. */
    void alCambiarEstado(@Observes PedidoCambioDeEstado e) {
        if (e.a(Pedido.CANCELADO)) {
            Agenda.liberar(e.pedido());
        }
    }
}
