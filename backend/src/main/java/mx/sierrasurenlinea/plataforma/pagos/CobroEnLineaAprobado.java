package mx.sierrasurenlinea.plataforma.pagos;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Evento síncrono: Mercado Pago aprobó un cobro pedido con {@link CobrosEnLinea#cobrar}. Se dispara
 * dentro de la transacción que lo registra; el observador debe aguantar recibirlo más de una vez.
 *
 * @param tarde el cobro ya no estaba pendiente (había vencido o se canceló) y aun así se pagó
 */
public record CobroEnLineaAprobado(Long negocioId, String origen, String referencia, String token, BigDecimal monto,
                                   String forma, String mpPagoId, Instant pagado, boolean tarde) {
}
