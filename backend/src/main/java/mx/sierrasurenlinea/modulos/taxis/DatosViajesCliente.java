package mx.sierrasurenlinea.modulos.taxis;

import jakarta.enterprise.context.ApplicationScoped;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.clientes.DatosDeCliente;

/** Al borrar la cuenta, los viajes quedan sin referencias, coordenadas ni notas del cliente. */
@ApplicationScoped
public class DatosViajesCliente implements DatosDeCliente {

    @Override
    public String clave() {
        return null;
    }

    @Override
    public void anonimizar(Cliente c) {
        Viaje.getEntityManager()
                .createQuery("update Viaje v set v.origenReferencia = null, v.destinoReferencia = null, v.origenLat = null,"
                        + " v.origenLng = null, v.destinoLat = null, v.destinoLng = null, v.notas = null"
                        + " where v.pedido in (select p from Pedido p where p.cliente = :c)")
                .setParameter("c", c).executeUpdate();
    }
}
