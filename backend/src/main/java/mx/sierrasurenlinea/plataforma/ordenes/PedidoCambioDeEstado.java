package mx.sierrasurenlinea.plataforma.ordenes;

/**
 * Evento síncrono: un pedido ya creado cambió de estado. Se dispara con {@code Event.fire} dentro
 * de la misma transacción, así que un observador puede cambiar datos (o cancelar con un error).
 * Lo escuchan los módulos que reaccionan a un cambio de otro módulo: agenda libera la hora al
 * cancelar y lealtad suma sellos y puntos al entregar.
 *
 * <p>Los observadores deben aguantar recibirlo más de una vez para el mismo cambio. Para avisar
 * al cliente después de guardar se usa {@link EstadoCambiado} (asíncrono, tras el commit).
 */
public record PedidoCambioDeEstado(Pedido pedido, String anterior, String nuevo) {

    public boolean a(String estado) {
        return estado.equals(nuevo) && !estado.equals(anterior);
    }
}
