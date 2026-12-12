package mx.sierrasurenlinea.modulos.taxis;

import jakarta.enterprise.context.ApplicationScoped;
import mx.sierrasurenlinea.plataforma.avisos.AvisoAlCliente;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;

import java.util.Optional;

/** El aviso al pasajero se dice en términos del viaje («Tu taxi llegó…»). */
@ApplicationScoped
public class AvisoDeViaje implements AvisoAlCliente {

    @Override
    public Optional<Aviso> para(Pedido p) {
        if (!Viajes.MODO.equals(p.modo)) {
            return Optional.empty();
        }
        Viaje v = Viaje.findById(p.id);
        return Optional.of(new Aviso("🚕 " + p.negocio.nombre + " · viaje " + p.folio,
                v == null ? null : Viajes.mensajeParaPasajero(v), "/" + p.negocio.slug));
    }
}
