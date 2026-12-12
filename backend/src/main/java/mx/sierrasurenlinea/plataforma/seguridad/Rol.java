package mx.sierrasurenlinea.plataforma.seguridad;

/** Roles del panel. Son constantes de texto para poder usarlas en {@code @RolesAllowed}. */
public final class Rol {
    /** Ve y edita todo: los cinco negocios, los usuarios y las visitas. */
    public static final String DUENO = "DUENO";
    /** Solo ve y edita su negocio. Hay uno por negocio. */
    public static final String ENCARGADO = "ENCARGADO";
    /** Atiende los pedidos de su negocio desde el celular (no edita el catálogo). */
    public static final String REPARTIDOR = "REPARTIDOR";
    /** Atiende citas de su negocio (estilista, barbero…). Solo ve su agenda. Lo da de alta el encargado. */
    public static final String EMPLEADO = "EMPLEADO";
    /** Sitio de taxis: pasa lista y despacha; edita unidades y choferes de su sitio. Puede haber varios. */
    public static final String BASE = "BASE";
    /** Sitio de taxis: maneja una unidad; solo ve su turno. */
    public static final String CHOFER = "CHOFER";

    private Rol() {
    }
}
