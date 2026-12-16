package mx.sierrasurenlinea.modulos.cobros;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.pagos.CobrosEnLinea;

import java.time.Duration;
import java.time.Instant;

/** {@link CobrosEnLinea} con Mercado Pago: cobros que piden otros módulos, en la cuenta del negocio. */
@ApplicationScoped
public class CobrosDeModulos implements CobrosEnLinea {

    @Inject
    Cobros cobros;

    @Override
    public boolean aceptaPagos(Negocio n) {
        if (!cobros.disponible()) {
            return false;
        }
        NegocioCobro c = NegocioCobro.findById(n.id);
        return c != null && c.conectado();
    }

    @Override
    public String cobrar(Cobro e) {
        Duration vigencia = e.vigencia() == null ? Cobros.VIGENCIA_ENLACE : e.vigencia();
        Pago g = cobros.crearTratamiento(e.negocio(), e.concepto(), e.monto(), e.clienteNombre(), e.clienteTelefono(), false);
        g.tipo = Pago.COBRO;
        g.origen = e.origen();
        g.origenRef = e.referencia();
        g.regreso = e.regreso();
        g.vence = g.creado.plus(vigencia);
        return g.token;
    }

    @Override
    public void cancelar(String token) {
        Pago.porToken(token).filter(g -> Pago.PENDIENTE.equals(g.estado)).ifPresent(g -> {
            g.estado = Pago.CANCELADO;
            g.actualizado = Instant.now();
        });
    }
}
