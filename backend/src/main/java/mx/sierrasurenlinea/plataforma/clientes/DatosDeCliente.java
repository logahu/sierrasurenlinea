package mx.sierrasurenlinea.plataforma.clientes;

import mx.sierrasurenlinea.plataforma.clientes.resource.MisDatosResource;

/**
 * Lo que un módulo guarda de un cliente, para «Mis datos» y «Borrar mi cuenta»
 * (reglas 3 y 4 del checklist legal de SSL).
 *
 * <p>El núcleo no conoce los módulos: cada módulo que guarda datos de clientes registra un bean
 * {@code @ApplicationScoped} que implementa esta interfaz, y {@link MisDatosResource} los junta
 * todos. Un módulo nuevo que guarde datos personales DEBE implementarla.
 */
public interface DatosDeCliente {

    /** Texto con que quedan los nombres de una cuenta borrada. */
    String ELIMINADO = "Cliente eliminado";

    /**
     * Nombre del apartado en el archivo de «Mis datos» (p. ej. {@code "pedidos"}), o null si el
     * módulo no exporta nada (solo anonimiza).
     */
    String clave();

    /** Orden del apartado en el archivo (menor primero). */
    default int orden() {
        return 100;
    }

    /** Lo que se guarda de este cliente en el módulo; Jackson lo convierte a JSON. */
    default Object exportar(Cliente c) {
        return null;
    }

    /**
     * Revisa si la cuenta se puede borrar ya; si no, lanza un error con el mensaje para el
     * cliente (p. ej. pedidos en curso). Se llama antes de anonimizar nada.
     */
    default void antesDeBorrar(Cliente c) {
    }

    /**
     * Quita los datos personales del cliente en lo que guarda el módulo. Corre dentro de la
     * misma transacción que el borrado de la cuenta.
     */
    default void anonimizar(Cliente c) {
    }
}
