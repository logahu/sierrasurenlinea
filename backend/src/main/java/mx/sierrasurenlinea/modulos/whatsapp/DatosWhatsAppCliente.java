package mx.sierrasurenlinea.modulos.whatsapp;

import jakarta.enterprise.context.ApplicationScoped;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.clientes.DatosDeCliente;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;

/**
 * Al borrar la cuenta se borran sus conversaciones de WhatsApp con todos los negocios del sitio.
 *
 * <p>No se exportan en «Mis datos»: el registro no comprueba que el teléfono sea de quien crea la cuenta, así
 * que alguien podría registrarse con un número ajeno y descargar sus conversaciones.
 */
@ApplicationScoped
public class DatosWhatsAppCliente implements DatosDeCliente {

    @Override
    public String clave() {
        return null;
    }

    @Override
    public void anonimizar(Cliente c) {
        if (c.telefono == null) {
            return;
        }
        WaMensaje.delete("conversacion.id in (select x.id from WaConversacion x where x.telefono = ?1)", c.telefono);
        WaConversacion.delete("telefono", c.telefono);
        // La bitácora conserva que alguien esperaba a una persona, pero no quién ni por qué.
        Bitacora.update("detalle = ?1 where accion = ?2 and detalle like ?3",
                ELIMINADO, PaseAPersona.ACCION, "%(" + c.telefono + ")%");
    }
}
