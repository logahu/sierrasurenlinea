package mx.sierrasurenlinea.modulos.pedidos;

import jakarta.enterprise.context.ApplicationScoped;
import mx.sierrasurenlinea.plataforma.avisos.AvisoAlCliente;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;

import java.util.Optional;

/** El aviso al cliente de un encargo dice quién lo lleva y abre su seguimiento. */
@ApplicationScoped
public class AvisoDeEncargo implements AvisoAlCliente {

    @Override
    public Optional<Aviso> para(Pedido p) {
        if (!Encargos.MODOS.contains(p.modo)) {
            return Optional.empty();
        }
        return Optional.of(new Aviso("🛵 " + p.negocio.nombre + " · " + p.folio, texto(p), "/" + p.negocio.slug));
    }

    static String texto(Pedido p) {
        String quien = p.repartidor == null ? null : p.repartidor.nombre;
        boolean viaje = "VIAJE".equals(p.modo);
        return switch (p.estado) {
            case Pedido.ACEPTADO -> quien == null ? "Aceptamos tu encargo. En un momento te decimos quién lo lleva."
                    : quien + (viaje ? " aceptó tu viaje." : " se encarga de tu pedido.");
            case Pedido.EN_CAMINO -> quien == null ? "Tu encargo va en camino."
                    : quien + (viaje ? " va por ti." : " va en camino con tu encargo.");
            case Pedido.ENTREGADO -> viaje ? "Llegaste. ¡Gracias por viajar con nosotros!" : "Tu encargo fue entregado. ¡Gracias!";
            case Pedido.CANCELADO -> "Tu encargo fue cancelado. Si tienes dudas, escríbenos por WhatsApp.";
            default -> "Recibimos tu encargo.";
        };
    }
}
