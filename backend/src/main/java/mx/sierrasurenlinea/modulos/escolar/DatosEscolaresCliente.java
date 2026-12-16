package mx.sierrasurenlinea.modulos.escolar;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.clientes.DatosDeCliente;

import java.util.List;

/**
 * El portal de padres en «Mis datos»: los alumnos a los que la cuenta tiene acceso. Al borrar la
 * cuenta se quita el acceso; el expediente es de la escuela y se queda con ella.
 */
@ApplicationScoped
public class DatosEscolaresCliente implements DatosDeCliente {

    @Inject
    PortalDePadres portal;

    @Override
    public String clave() {
        return "escuela";
    }

    @Override
    public int orden() {
        return 40;
    }

    @Override
    public List<PortalDePadres.HijoExportado> exportar(Cliente c) {
        return portal.exportar(c);
    }

    @Override
    public void anonimizar(Cliente c) {
        portal.desligar(c);
    }
}
