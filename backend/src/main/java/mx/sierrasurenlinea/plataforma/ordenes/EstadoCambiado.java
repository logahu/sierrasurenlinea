package mx.sierrasurenlinea.plataforma.ordenes;

/** Evento: un pedido cambió de estado (se avisa al cliente después de guardar). */
public record EstadoCambiado(Long pedidoId) {
}
