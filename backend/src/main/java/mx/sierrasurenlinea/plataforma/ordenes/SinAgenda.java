package mx.sierrasurenlinea.plataforma.ordenes;

import io.quarkus.arc.DefaultBean;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.comun.Errores;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** {@link ReservaDeCita} cuando no hay módulo de agenda. */
@DefaultBean
@ApplicationScoped
public class SinAgenda implements ReservaDeCita {

    @Override
    public void apartar(Pedido p, LocalDate fecha, LocalTime hora, Long empleadoId, List<PedidoLinea> lineas) {
        throw Errores.de(Status.CONFLICT, "Este negocio no agenda citas en línea.");
    }

    @Override
    public boolean esChoque(Throwable e) {
        return false;
    }
}
