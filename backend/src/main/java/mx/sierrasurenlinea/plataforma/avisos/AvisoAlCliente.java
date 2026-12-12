package mx.sierrasurenlinea.plataforma.avisos;

import mx.sierrasurenlinea.plataforma.ordenes.Pedido;

import java.util.Optional;

/**
 * Texto del aviso push al cliente cuando cambia su pedido, para módulos que lo dicen distinto
 * (p. ej. taxis: «Tu taxi llegó»). Si ningún módulo responde, {@link Notificador} usa el
 * mensaje genérico de pedidos.
 */
public interface AvisoAlCliente {

    record Aviso(String titulo, String cuerpo, String url) {
    }

    /** El aviso para este pedido, o vacío si no es de este módulo. */
    Optional<Aviso> para(Pedido p);
}
