package mx.sierrasurenlinea.modulos.cobros;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import mx.sierrasurenlinea.plataforma.ordenes.Anticipos;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;

/** Anticipo con Mercado Pago al apartar una cita, si el negocio lo pide y los cobros están encendidos. */
@ApplicationScoped
public class AnticiposEnLinea implements Anticipos {

    @Inject
    Cobros cobros;

    @Override
    public String crear(Pedido p) {
        if (!cobros.disponible()) {
            return null;
        }
        NegocioCobro cobro = NegocioCobro.findById(p.negocio.id);
        return cobro != null && cobro.pideAnticipo() ? cobros.crearAnticipo(p, cobro).token : null;
    }
}
