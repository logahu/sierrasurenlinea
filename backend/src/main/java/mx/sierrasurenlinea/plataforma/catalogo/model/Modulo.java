package mx.sierrasurenlinea.plataforma.catalogo.model;

/**
 * Nombres con que se guarda cada módulo en la tabla {@code negocio_modulo}. Un negocio usa un
 * módulo si tiene su renglón con {@code activo = true} (ver {@link Negocio#tieneModulo(String)}).
 * Un módulo nuevo agrega aquí su nombre; no hace falta otra columna en {@code negocio}.
 */
public final class Modulo {

    /** Citas con horarios libres. */
    public static final String AGENDA = "agenda";
    /** Recepcionista IA que contesta el WhatsApp del negocio. */
    public static final String WHATSAPP = "whatsapp";
    /** Sitio de taxis: viajes, choferes y unidades. */
    public static final String TAXIS = "taxis";
    /** Control escolar: niveles, ciclos, grupos, alumnos y tutores de una escuela particular. */
    public static final String ESCOLAR = "escolar";

    /** Todos los módulos que se pueden prender, en el orden en que los muestra el panel. */
    public static final java.util.List<String> TODOS = java.util.List.of(AGENDA, WHATSAPP, TAXIS, ESCOLAR);

    private Modulo() {
    }
}
