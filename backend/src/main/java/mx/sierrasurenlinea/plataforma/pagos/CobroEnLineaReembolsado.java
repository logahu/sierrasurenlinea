package mx.sierrasurenlinea.plataforma.pagos;

/** Evento síncrono: un cobro en línea aprobado se reembolsó (o hubo contracargo) en Mercado Pago. */
public record CobroEnLineaReembolsado(Long negocioId, String origen, String referencia, String token) {
}
