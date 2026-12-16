package mx.sierrasurenlinea.plataforma.pagos;

import io.quarkus.arc.DefaultBean;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;

/** {@link CobrosEnLinea} cuando no hay módulo de cobros: no se aceptan pagos en línea. */
@DefaultBean
@ApplicationScoped
public class SinCobrosEnLinea implements CobrosEnLinea {

    @Override
    public boolean aceptaPagos(Negocio n) {
        return false;
    }

    @Override
    public String cobrar(Cobro cobro) {
        throw Errores.de(Status.CONFLICT, "Este negocio no recibe pagos en línea.");
    }

    @Override
    public void cancelar(String token) {
    }
}
