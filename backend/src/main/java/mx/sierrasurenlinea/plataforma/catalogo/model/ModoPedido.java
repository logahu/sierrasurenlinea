package mx.sierrasurenlinea.plataforma.catalogo.model;

import java.util.Set;

/** Cómo se piden en línea los productos de un negocio (pedidos con carrito). */
public final class ModoPedido {

    /** Venta: entrega a domicilio o recoger en el negocio. */
    public static final String COMPRA = "COMPRA";
    /** Renta: fecha del evento obligatoria; se lleva al lugar del evento. */
    public static final String RENTA = "RENTA";
    /** Cita: el cliente pide ver el producto en persona (autos). */
    public static final String CITA = "CITA";
    /**
     * Cotización: sin carrito. El negocio muestra sus trabajos (galería de fotos) y el cliente
     * pide precio por WhatsApp mandando fotos de lo que quiere arreglar (tapicería).
     */
    public static final String COTIZA = "COTIZA";
    /**
     * Solo informes: sin carrito. El negocio muestra lo que ofrece con precios de referencia y el
     * cliente pregunta por WhatsApp (escuelas, consultorías, profesionistas).
     */
    public static final String INFORMES = "INFORMES";

    public static final Set<String> TODOS = Set.of(COMPRA, RENTA, CITA, COTIZA, INFORMES);

    /** Modos que reciben pedidos con carrito en el sitio (todos menos la cotización y los informes). */
    public static boolean conCarrito(String modo) {
        return modo != null && !COTIZA.equals(modo) && !INFORMES.equals(modo);
    }

    private ModoPedido() {
    }
}
