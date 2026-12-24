package mx.sierrasurenlinea.modulos.escolar;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Lo que entra y sale por la API de cobranza escolar. Importes en pesos. */
public final class CobranzaDtos {

    private CobranzaDtos() {
    }

    public record ConfigCobranza(
            @Min(value = 1, message = "El día límite va del 1 al 28.") @Max(value = 28, message = "El día límite va del 1 al 28.") int diaLimite,
            @NotNull @DecimalMin(value = "0", message = "El recargo no puede ser negativo.") BigDecimal recargoMonto,
            @NotNull @DecimalMin(value = "0", message = "El recargo no puede ser negativo.")
            @DecimalMax(value = "100", message = "El porcentaje de recargo va de 0 a 100.") BigDecimal recargoPorcentaje) {
    }

    public record ConceptoDto(Long id, String nombre, String tipo, String nivel, BigDecimal monto, boolean activo) {
        static ConceptoDto de(Concepto c) {
            return new ConceptoDto(c.id, c.nombre, c.tipo, c.nivel == null ? null : c.nivel.name(), c.monto, c.activo);
        }
    }

    public record EdicionConcepto(
            @NotBlank(message = "Escribe el nombre del concepto.") @Size(max = 80) String nombre,
            @NotBlank(message = "Falta el tipo.") String tipo,
            /** Vacío = todos los niveles. */
            String nivel,
            @NotNull(message = "Falta el monto.") @DecimalMin(value = "0.01", message = "El monto debe ser mayor que cero.") BigDecimal monto,
            boolean activo) {
    }

    public record EdicionBeca(
            /** 0 quita la beca. */
            @NotNull @DecimalMin(value = "0", message = "La beca va de 0 a 100 %.") @DecimalMax(value = "100", message = "La beca va de 0 a 100 %.") BigDecimal porcentaje,
            @Size(max = 120) String motivo) {
    }

    public record BecaDto(Long alumnoId, Long cicloId, String ciclo, BigDecimal porcentaje, String motivo) {
    }

    public record GeneracionDeCargos(
            @NotNull(message = "Falta el concepto.") Long conceptoId,
            @NotBlank(message = "Falta el periodo, por ejemplo 2026-09.") String periodo,
            /** Vacía = el día límite del periodo. */
            LocalDate vence) {
    }

    public record ResultadoGeneracion(int generados, int yaExistian, BigDecimal total) {
    }

    public record NuevoCargo(
            @NotNull(message = "Falta el concepto.") Long conceptoId,
            /** Vacío = el del concepto. */
            @DecimalMin(value = "0.01", message = "El monto debe ser mayor que cero.") BigDecimal monto,
            @Size(max = 120) String descripcion,
            /** Vacía = hoy. */
            LocalDate vence) {
    }

    public record CargoDto(Long id, String descripcion, String concepto, String tipo, String periodo, BigDecimal monto,
                           BigDecimal descuento, BigDecimal recargo, BigDecimal pagado, BigDecimal saldo, LocalDate vence,
                           String estado, boolean vencido) {
    }

    public record NuevoPago(
            @NotNull(message = "Falta el monto.") @DecimalMin(value = "0.01", message = "El pago debe ser mayor que cero.") BigDecimal monto,
            @NotBlank(message = "Falta la forma de pago.") String forma,
            @Size(max = 60) String referencia,
            /** Vacía = hoy. */
            LocalDate fecha,
            /** Cargos a pagar, en ese orden; vacío = los más antiguos primero. */
            List<Long> cargos) {
    }

    public record Aplicacion(Long cargoId, String descripcion, BigDecimal monto) {
    }

    public record PagoDto(Long id, int folio, BigDecimal monto, String forma, String referencia, LocalDate fecha,
                          String estado, String motivoCancelacion, List<Aplicacion> aplicado) {
    }

    /** Recibo para imprimir o mandar. grupo, rvoe y cct = los del ciclo actual, si está inscrito. cobro = quién lo recibió. */
    public record Recibo(String escuela, String rvoe, String cct, String direccion, String telefonoEscuela,
                         Long alumnoId, String alumno, String grupo, String tutor, String telefono, String cobro, PagoDto pago) {
    }

    /** Un pago hecho en el portal de familias. sinAplicar = lo que no tuvo cargo pendiente al que aplicarse. */
    public record PagoEnLineaDto(Long pagoId, int folio, Long alumnoId, String alumno, String tutor, BigDecimal monto,
                                 BigDecimal sinAplicar, Instant recibido, boolean reembolsado) {
    }

    public record CancelacionPago(@NotBlank(message = "Escribe por qué se cancela el pago.") @Size(max = 200) String motivo) {
    }

    /** beca = la del ciclo actual, o null. */
    public record EstadoDeCuenta(Long alumnoId, String alumno, BigDecimal saldo, BigDecimal saldoVencido,
                                 BecaDto beca, List<CargoDto> cargos, List<PagoDto> pagos) {
    }

    public record Adeudo(Long alumnoId, String alumno, String grupo, int cargosVencidos, BigDecimal saldoVencido,
                         BigDecimal saldo, String tutor, String telefono) {
    }
}
