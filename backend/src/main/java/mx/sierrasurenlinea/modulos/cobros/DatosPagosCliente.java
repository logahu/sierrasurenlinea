package mx.sierrasurenlinea.modulos.cobros;

import jakarta.enterprise.context.ApplicationScoped;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.clientes.DatosDeCliente;

/** Al borrar la cuenta, los pagos se conservan sin el nombre ni el teléfono del cliente. */
@ApplicationScoped
public class DatosPagosCliente implements DatosDeCliente {

    @Override
    public String clave() {
        return null;
    }

    @Override
    public void anonimizar(Cliente c) {
        Pago.getEntityManager()
                .createQuery("update Pago g set g.clienteNombre = :n, g.clienteTelefono = '-'"
                        + " where g.pedido in (select p from Pedido p where p.cliente = :c)")
                .setParameter("n", ELIMINADO).setParameter("c", c).executeUpdate();
    }
}
