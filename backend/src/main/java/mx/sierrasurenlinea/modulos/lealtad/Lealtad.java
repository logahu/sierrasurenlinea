package mx.sierrasurenlinea.modulos.lealtad;

import jakarta.enterprise.context.ApplicationScoped;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;
import mx.sierrasurenlinea.plataforma.ordenes.PedidoCambioDeEstado;

import java.time.Instant;

/**
 * Reglas del programa de lealtad. Un servicio entregado suma un sello y sus puntos, una sola vez,
 * al cliente con cuenta (o al que tiene el mismo teléfono). El servicio que se dio gratis no suma.
 */
@ApplicationScoped
public class Lealtad {

    /** Saldo de un cliente en un negocio. */
    public record Saldo(int puntos, int sellos, int sellosMeta, int gratisDisponibles, int sellosParaElSiguiente) {
    }

    public static Saldo saldo(Negocio n, Cliente c) {
        Object[] r = MovimientoLealtad.getEntityManager().createQuery(
                        "select coalesce(sum(m.puntos), 0), coalesce(sum(m.sellos), 0) from MovimientoLealtad m"
                                + " where m.negocio = ?1 and m.cliente = ?2 and m.estado <> ?3", Object[].class)
                .setParameter(1, n).setParameter(2, c).setParameter(3, MovimientoLealtad.CANCELADO)
                .getSingleResult();
        int puntos = ((Number) r[0]).intValue();
        int sellos = Math.max(0, ((Number) r[1]).intValue());
        int meta = NegocioLealtad.de(n).sellosMeta;
        return new Saldo(puntos, sellos, meta, sellos / meta, meta - (sellos % meta));
    }

    /** El cliente del pedido: el que lo hizo con su cuenta o, si no, el que tiene ese teléfono. */
    public static Cliente clienteDe(Pedido p) {
        if (p.cliente != null) {
            return p.cliente;
        }
        String tel = Cliente.normalizarTelefono(p.clienteTelefono);
        return tel == null ? null : Cliente.porTelefono(tel).orElse(null);
    }

    /** Pedido o viaje entregado: suma su sello y sus puntos, si el negocio tiene programa activo. */
    void alCambiarEstado(@jakarta.enterprise.event.Observes PedidoCambioDeEstado e) {
        if (e.a(Pedido.ENTREGADO)) {
            acumular(e.pedido());
        }
    }

    /** Se llama cuando el pedido queda entregado (en la misma transacción). */
    public void acumular(Pedido p) {
        NegocioLealtad cfg = NegocioLealtad.<NegocioLealtad>findByIdOptional(p.negocio.id).orElse(null);
        if (cfg == null || !cfg.activo || !Pedido.ENTREGADO.equals(p.estado)) {
            return;
        }
        Cliente c = clienteDe(p);
        if (c == null || !c.activo) {
            return; // sin cuenta no hay tarjeta de lealtad
        }
        boolean fueGratis = MovimientoLealtad.count("pedido = ?1 and tipo = ?2 and estado <> ?3",
                p, MovimientoLealtad.GRATIS, MovimientoLealtad.CANCELADO) > 0;
        if (fueGratis) {
            return;
        }
        if (cfg.daSellos() && MovimientoLealtad.count("pedido = ?1 and tipo = ?2", p, MovimientoLealtad.SELLO) == 0) {
            MovimientoLealtad m = nuevo(p, c, MovimientoLealtad.SELLO);
            m.sellos = 1;
            m.detalle = "Servicio " + p.folio;
            m.persist();
        }
        int puntos = cfg.puntosPor(p.totalEstimado);
        if (puntos > 0 && MovimientoLealtad.count("pedido = ?1 and tipo = ?2", p, MovimientoLealtad.PUNTOS) == 0) {
            MovimientoLealtad m = nuevo(p, c, MovimientoLealtad.PUNTOS);
            m.puntos = puntos;
            m.detalle = "Servicio " + p.folio + " por $" + p.totalEstimado.toPlainString();
            m.persist();
        }
    }

    private static MovimientoLealtad nuevo(Pedido p, Cliente c, String tipo) {
        MovimientoLealtad m = new MovimientoLealtad();
        m.negocio = p.negocio;
        m.cliente = c;
        m.pedido = p;
        m.tipo = tipo;
        m.creado = Instant.now();
        m.actualizado = m.creado;
        return m;
    }

    /** Devuelve los puntos de un canje cancelado y la existencia del premio. */
    static void cancelarCanje(MovimientoLealtad m) {
        m.estado = MovimientoLealtad.CANCELADO;
        m.actualizado = Instant.now();
        if (m.recompensa != null && m.recompensa.existencias != null) {
            m.recompensa.existencias++;
        }
    }
}
