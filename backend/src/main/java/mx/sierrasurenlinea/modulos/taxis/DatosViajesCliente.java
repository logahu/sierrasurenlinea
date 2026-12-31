package mx.sierrasurenlinea.modulos.taxis;

import jakarta.enterprise.context.ApplicationScoped;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.clientes.DatosDeCliente;

import java.time.Instant;
import java.util.List;

/**
 * «Mis datos» trae las calificaciones y quejas de taxis. Al borrar la cuenta, los viajes quedan sin
 * referencias, coordenadas ni notas del cliente, y sus opiniones sin el texto que escribió.
 */
@ApplicationScoped
public class DatosViajesCliente implements DatosDeCliente {

    public record MiCalificacion(String viaje, int estrellas, String comentario, Instant creado) {
    }

    public record OpinionesExportadas(List<MiCalificacion> calificaciones, List<Opiniones.QuejaDto> quejas) {
    }

    @Override
    public String clave() {
        return "opinionesDeTaxis";
    }

    @Override
    public Object exportar(Cliente c) {
        return new OpinionesExportadas(
                CalificacionViaje.<CalificacionViaje>list("viaje.pedido.cliente = ?1 order by creado desc", c).stream()
                        .map(x -> new MiCalificacion(x.viaje.pedido.folio, x.estrellas, x.comentario, x.creado)).toList(),
                Opiniones.mias(c));
    }

    @Override
    public void anonimizar(Cliente c) {
        var em = Viaje.getEntityManager();
        em.createQuery("update Viaje v set v.origenReferencia = null, v.destinoReferencia = null, v.origenLat = null,"
                        + " v.origenLng = null, v.destinoLat = null, v.destinoLng = null, v.notas = null"
                        + " where v.pedido in (select p from Pedido p where p.cliente = :c)")
                .setParameter("c", c).executeUpdate();
        em.createQuery("update CalificacionViaje x set x.comentario = null"
                        + " where x.viaje in (select v from Viaje v where v.pedido.cliente = :c)")
                .setParameter("c", c).executeUpdate();
        em.createQuery("update QuejaTaxi q set q.cliente = null, q.texto = :t where q.cliente = :c")
                .setParameter("t", "Texto eliminado a petición del cliente.").setParameter("c", c).executeUpdate();
    }
}
