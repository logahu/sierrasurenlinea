package mx.sierrasurenlinea.modulos.pedidos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import mx.sierrasurenlinea.plataforma.catalogo.model.OpcionesPlatillo;

import java.math.BigDecimal;
import java.util.List;

/**
 * Lo que manda el sitio al hacer un pedido y lo que regresa (antes dentro de PedidoResource).
 * Los nombres de los campos son el JSON que usa el frontend: no cambiarlos.
 */
public final class PedidoDtos {

    private PedidoDtos() {
    }

    public record NuevoPedido(
            @NotBlank String negocio,
            @NotBlank @Size(max = 60) String tipo,
            @NotBlank String modo,
            /** Si no se mandan, se usan los de la cuenta del cliente. */
            @Size(max = 80) String nombre,
            String telefono,
            @NotBlank(message = "Falta a dónde lo llevamos.") @Size(max = 300) String entregar,
            @Size(max = 80) String zona,
            /** Colonia elegida o escrita en «Otra». */
            @Size(max = 100) String colonia,
            boolean coloniaOtra,
            @DecimalMin("0") BigDecimal total,
            @NotBlank @Size(max = 4000) String mensaje,
            /** Punto de entrega marcado en el mapa (opcional). */
            Double lat,
            Double lng,
            /** Comida a domicilio: lugar y órdenes por persona (el total lo calcula el servidor). */
            @Valid ComidaPedida comida,
            /** Para cuándo es ("Lo antes posible" o el día y la hora); opcional. */
            @Size(max = 120) String cuando) {
    }

    /** Un platillo pedido: cuántos, con qué opciones y una nota. */
    public record RenglonComida(
            @NotNull Long platilloId,
            @Min(1) @Max(20) int cantidad,
            @Size(max = 20) List<OpcionesPlatillo.Elegida> opciones,
            @Size(max = 200) String nota) {
    }

    /** La orden de una persona (quien pide o alguien más). */
    public record OrdenPersona(
            @Size(max = 60) String persona,
            @NotEmpty @Size(max = 30) List<@Valid @NotNull RenglonComida> renglones) {
    }

    public record ComidaPedida(
            @NotNull Long restauranteId,
            @NotEmpty(message = "Agrega al menos un platillo.") @Size(max = 10, message = "Máximo 10 personas por pedido.")
            List<@Valid @NotNull OrdenPersona> ordenes) {
    }

    /**
     * cuando: en citas con agenda, el horario apartado («Martes 17 de noviembre, 11:00 a 13:00 con Ana»).
     * pago: si el negocio pide anticipo en línea, el cobro que hay que pagar (/pago/&lt;pago&gt;) para confirmar la cita.
     */
    public record PedidoRegistrado(Long id, String folio, BigDecimal total, String cuando, String pago) {
    }

    public record LineaPedida(@NotNull Long productoId, @Min(1) @Max(99) int cantidad) {
    }

    /** Pedido con carrito, igual para todos los negocios que venden o rentan. */
    public record PedidoCarrito(
            @NotBlank String negocio,
            @NotEmpty(message = "Tu pedido está vacío.") @Size(max = 30, message = "Máximo 30 productos por pedido.")
            List<@Valid @NotNull LineaPedida> lineas,
            /** DOMICILIO o RECOGER (solo cuenta en compras). */
            String entrega,
            @Size(max = 300) String entregar,
            @Size(max = 120) String cuando,
            @Size(max = 500) String notas,
            @Size(max = 100) String colonia,
            boolean coloniaOtra,
            boolean mayorDeEdad,
            @Size(max = 80) String nombre,
            String telefono,
            @NotBlank @Size(max = 4000) String mensaje,
            /** Punto de entrega marcado en el mapa (opcional). */
            Double lat,
            Double lng,
            /** Negocios con agenda: el horario elegido. */
            @Valid CitaPedida cita) {
    }

    /** Horario apartado: día (2026-11-18), hora (11:00) y con quién (vacío = cualquiera). */
    public record CitaPedida(@NotBlank String fecha, @NotBlank String hora, Long empleadoId) {
    }
}
