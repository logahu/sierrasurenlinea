package mx.sierrasurenlinea.plataforma.catalogo.model;

import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.comun.Errores;

import java.util.List;
import java.util.Locale;

/**
 * Cómo contactan los clientes a un negocio: junta en una sola elección el tipo ({@link TipoNegocio})
 * y el modo de pedido ({@link ModoPedido}), que es lo que decide cómo se ve y funciona su página.
 */
public enum FormaDeAtencion {
    /** Compran en línea: carrito, entrega a domicilio o recoger (florería, vinatería). */
    COMPRA(TipoNegocio.VENTA, ModoPedido.COMPRA),
    /** Rentan para un evento: carrito con fecha (inflables, mobiliario). */
    RENTA(TipoNegocio.RENTA, ModoPedido.RENTA),
    /** Hacen cita: agenda y anticipo (dentista, estética, autos). */
    CITA(TipoNegocio.VENTA, ModoPedido.CITA),
    /** Piden cotización por WhatsApp con fotos, sin carrito (tapicería, talleres). */
    COTIZA(TipoNegocio.VENTA, ModoPedido.COTIZA),
    /** Solo informes: servicios con precio de referencia y WhatsApp, sin carrito (escuelas, consultorías). */
    INFORMES(TipoNegocio.VENTA, ModoPedido.INFORMES),
    /** Mandados y viajes a domicilio con su propio formulario (Encarguitos, taxis). */
    SERVICIO(TipoNegocio.SERVICIO, null);

    public static final List<String> CLAVES = List.of("COMPRA", "RENTA", "CITA", "COTIZA", "INFORMES", "SERVICIO");

    public final TipoNegocio tipo;
    public final String modoPedido;

    FormaDeAtencion(TipoNegocio tipo, String modoPedido) {
        this.tipo = tipo;
        this.modoPedido = modoPedido;
    }

    public static FormaDeAtencion de(String clave) {
        try {
            return valueOf(clave == null ? "" : clave.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw Errores.de(Status.BAD_REQUEST, "Elige cómo lo contactan sus clientes.");
        }
    }

    /** La de un negocio ya existente, según su tipo y su modo de pedido. */
    public static FormaDeAtencion deNegocio(Negocio n) {
        if (n.tipo == TipoNegocio.SERVICIO) {
            return SERVICIO;
        }
        String modo = n.modoPedido();
        for (FormaDeAtencion f : values()) {
            if (f.modoPedido != null && f.modoPedido.equals(modo)) {
                return f;
            }
        }
        return n.tipo == TipoNegocio.RENTA ? RENTA : COMPRA;
    }

    public void aplicarA(Negocio n) {
        n.tipo = tipo;
        n.modoPedido = modoPedido;
    }

    /** Para la bitácora. */
    public String nombre() {
        return switch (this) {
            case COMPRA -> "Compran en línea";
            case RENTA -> "Rentan para un evento";
            case CITA -> "Hacen cita";
            case COTIZA -> "Piden cotización";
            case INFORMES -> "Solo informes";
            case SERVICIO -> "Mandados y viajes";
        };
    }
}
