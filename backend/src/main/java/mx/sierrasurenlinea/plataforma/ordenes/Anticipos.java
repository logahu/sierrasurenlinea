package mx.sierrasurenlinea.plataforma.ordenes;

/**
 * Anticipo en línea al apartar una cita. Lo implementa el módulo de cobros; sin él,
 * {@link SinAnticipos} no cobra nada por adelantado.
 */
public interface Anticipos {

    /**
     * Si el negocio pide anticipo, deja el pedido por pagar y devuelve el token del pago para
     * mandar al cliente a pagar; si no, null.
     */
    String crear(Pedido p);
}
