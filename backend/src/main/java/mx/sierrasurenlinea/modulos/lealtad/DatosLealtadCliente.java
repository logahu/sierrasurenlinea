package mx.sierrasurenlinea.modulos.lealtad;

import jakarta.enterprise.context.ApplicationScoped;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.clientes.DatosDeCliente;

import java.time.Instant;
import java.util.List;

/** Puntos y sellos del cliente en «Mis datos» (no guardan datos personales que anonimizar). */
@ApplicationScoped
public class DatosLealtadCliente implements DatosDeCliente {

    public record MovimientoExportado(String negocio, String tipo, int puntos, int sellos, String estado,
                                      String detalle, Instant creado) {
    }

    @Override
    public String clave() {
        return "lealtad";
    }

    @Override
    public int orden() {
        return 30;
    }

    @Override
    public List<MovimientoExportado> exportar(Cliente c) {
        return MovimientoLealtad.<MovimientoLealtad>find(
                        "select m from MovimientoLealtad m join fetch m.negocio where m.cliente = ?1 order by m.creado desc", c)
                .list().stream()
                .map(m -> new MovimientoExportado(m.negocio.nombre, m.tipo, m.puntos, m.sellos, m.estado, m.detalle, m.creado))
                .toList();
    }
}
