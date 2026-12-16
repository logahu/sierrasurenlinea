package mx.sierrasurenlinea.plataforma.pagos;

import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;

import java.math.BigDecimal;
import java.time.Duration;

/**
 * Cobro en línea que pide otro módulo (por ejemplo, la colegiatura que paga un tutor desde el portal
 * de padres). Lo implementa el módulo de cobros con la cuenta de Mercado Pago del negocio; sin él,
 * {@link SinCobrosEnLinea} dice que no se aceptan pagos.
 *
 * <p>Cuando el pago se aprueba o se reembolsa se dispara {@link CobroEnLineaAprobado} o
 * {@link CobroEnLineaReembolsado}, dentro de la transacción que lo registra.
 */
public interface CobrosEnLinea {

    /** ¿Puede este negocio recibir pagos en línea ahora (servidor configurado y cuenta conectada)? */
    boolean aceptaPagos(Negocio n);

    /**
     * Crea el cobro y devuelve su token; al cliente se le manda a {@code /pago/{token}} del sitio.
     *
     * @param origen     quién lo pide, para reconocer después el evento (p. ej. "escolar")
     * @param referencia el identificador del cobro en ese módulo
     * @param regreso    ruta del sitio a la que vuelve el cliente al terminar (p. ej. "/cuenta/escuela/12"), o null
     */
    String cobrar(Cobro cobro);

    /** Cancela un cobro que sigue pendiente (por ejemplo, porque el cliente pidió otro). Si ya no lo está, no hace nada. */
    void cancelar(String token);

    record Cobro(Negocio negocio, String origen, String referencia, String concepto, BigDecimal monto,
                 String clienteNombre, String clienteTelefono, String regreso, Duration vigencia) {
    }
}
