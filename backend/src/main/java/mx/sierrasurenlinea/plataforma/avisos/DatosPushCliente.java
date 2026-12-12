package mx.sierrasurenlinea.plataforma.avisos;

import jakarta.enterprise.context.ApplicationScoped;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.clientes.DatosDeCliente;

/** Celulares del cliente con avisos activos: se cuentan en «Mis datos» y se borran con la cuenta. */
@ApplicationScoped
public class DatosPushCliente implements DatosDeCliente {

    @Override
    public String clave() {
        return "dispositivosConAvisos";
    }

    @Override
    public int orden() {
        return 10;
    }

    @Override
    public Long exportar(Cliente c) {
        return PushCliente.count("cliente", c);
    }

    @Override
    public void anonimizar(Cliente c) {
        PushCliente.delete("cliente", c);
    }
}
