package mx.sierrasurenlinea.modulos.lealtad;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Lo que entra y sale del programa de lealtad en el panel (antes dentro de AdminLealtadResource;
 * la tarjeta y los movimientos también los usa la vista del cliente). Los nombres de los campos son
 * el JSON que usa el frontend: no cambiarlos.
 */
public final class LealtadDtos {

    private LealtadDtos() {
    }

    public record Configuracion(boolean activo, boolean sellosActivo, int sellosMeta, BigDecimal gratisTope,
                                boolean puntosActivo, int pesosPorPunto, String terminos,
                                long clientes, long canjesPendientes) {
    }

    public record EdicionConfiguracion(
            boolean activo,
            boolean sellosActivo,
            @Min(value = 2, message = "La meta mínima es de 2 servicios.")
            @Max(value = 50, message = "La meta máxima es de 50 servicios.") int sellosMeta,
            @DecimalMin(value = "0", message = "El tope no puede ser negativo.")
            @DecimalMax(value = "100000", message = "El tope es demasiado alto.") BigDecimal gratisTope,
            boolean puntosActivo,
            @Min(value = 1, message = "Mínimo 1 peso por punto.")
            @Max(value = 1000, message = "Máximo 1000 pesos por punto.") int pesosPorPunto,
            @Size(max = 600, message = "Máximo 600 letras.") String terminos) {
    }

    public record RecompensaDto(Long id, String nombre, String descripcion, int puntos, Integer existencias,
                                String fotoUrl, boolean activa, int orden) {
        public static RecompensaDto de(Recompensa r) {
            return new RecompensaDto(r.id, r.nombre, r.descripcion, r.puntos, r.existencias, r.fotoUrl, r.activa,
                    r.orden);
        }
    }

    public record EdicionRecompensa(
            @NotBlank(message = "Escribe el nombre del premio.") @Size(max = 80, message = "Máximo 80 letras.") String nombre,
            @Size(max = 300, message = "Máximo 300 letras.") String descripcion,
            @Min(value = 1, message = "El premio debe costar al menos 1 punto.")
            @Max(value = 100000, message = "Demasiados puntos.") int puntos,
            @Min(value = 0, message = "Las existencias no pueden ser negativas.") Integer existencias,
            @Size(max = 500) String fotoUrl,
            boolean activa,
            int orden) {
    }

    public record MovimientoDto(Long id, String tipo, int puntos, int sellos, String estado, String detalle,
                                String clienteNombre, String clienteTelefono, String recompensa, String folio,
                                Instant creado) {
        public static MovimientoDto de(MovimientoLealtad m) {
            return new MovimientoDto(m.id, m.tipo, m.puntos, m.sellos, m.estado, m.detalle, m.cliente.nombre,
                    m.cliente.telefono, m.recompensa == null ? null : m.recompensa.nombre,
                    m.pedido == null ? null : m.pedido.folio, m.creado);
        }
    }

    public record Tarjeta(Long clienteId, String nombre, String telefono, Lealtad.Saldo saldo,
                          List<MovimientoDto> movimientos) {
    }

    public record CambioCanje(@NotBlank String estado) {
    }

    public record ServicioGratis(@Size(max = 20) String folio, @Size(max = 200) String detalle) {
    }

    public record Ajuste(int puntos, int sellos,
                         @NotBlank(message = "Escribe el motivo del ajuste.") @Size(max = 200) String motivo) {
    }
}
