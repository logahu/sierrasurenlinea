package mx.sierrasurenlinea.modulos.taxis;

import mx.sierrasurenlinea.plataforma.clientes.Cliente;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * «Mis viajes»: los que el pasajero ya terminó o canceló con un sitio, del más reciente al más viejo.
 * Los que siguen en curso o programados se ven aparte. No lleva teléfonos ni mensajes.
 */
public final class MisViajes {

    static final int POR_PAGINA = 10;

    private static final List<String> CERRADOS = List.of(Viaje.TERMINADO, Viaje.CANCELADO);

    private MisViajes() {
    }

    public record Taxi(String numero, String placas, String modelo, String color) {
        static Taxi de(TaxiUnidad u) {
            return u == null ? null : new Taxi(u.numero, u.placas, u.modelo, u.color);
        }
    }

    /**
     * {@code costo}: lo cobrado o, si el chofer no lo capturó, el aproximado ({@code aproximado}); null si se canceló.
     * {@code puedeCalificar}: terminó hace menos de 7 días y aún no lo califica.
     */
    public record MiViaje(Long id, String folio, String sitio, String estado, Instant fecha,
                          String origen, String origenReferencia, BigDecimal origenLat, BigDecimal origenLng,
                          String destino, String destinoReferencia, BigDecimal destinoLat, BigDecimal destinoLng,
                          int pasajeros, BigDecimal costo, boolean aproximado, TaxiDtos.ChoferBreve chofer, Taxi taxi,
                          String canceladoPor, String motivoCancelacion, Integer calificacion, boolean puedeCalificar) {
    }

    public record Pagina(List<MiViaje> viajes, long total, int pagina, int porPagina) {
    }

    static Pagina de(Cliente c, Long negocioId, int pagina) {
        int p = Math.max(0, pagina);
        List<Viaje> viajes = Viaje.<Viaje>find("select v from Viaje v join fetch v.pedido p join fetch v.negocio"
                        + " left join fetch v.chofer left join fetch v.unidad"
                        + " where p.cliente = ?1 and v.negocio.id = ?2 and v.estado in ?3 order by v.creado desc, v.id desc",
                c, negocioId, CERRADOS).page(p, POR_PAGINA).list();
        long total = Viaje.count("pedido.cliente = ?1 and negocio.id = ?2 and estado in ?3", c, negocioId, CERRADOS);
        List<Long> ids = viajes.stream().map(v -> v.id).toList();
        Map<Long, Integer> estrellas = ids.isEmpty() ? Map.of()
                : CalificacionViaje.<CalificacionViaje>list("id in ?1", ids).stream()
                        .collect(Collectors.toMap(x -> x.id, x -> x.estrellas));
        Instant limite = Instant.now().minus(Opiniones.PLAZO);
        return new Pagina(viajes.stream().map(v -> dto(v, estrellas.get(v.id), limite)).toList(), total, p, POR_PAGINA);
    }

    private static MiViaje dto(Viaje v, Integer estrellas, Instant limite) {
        boolean terminado = Viaje.TERMINADO.equals(v.estado);
        BigDecimal costo = !terminado ? null : v.cobrado != null ? v.cobrado : v.estimado;
        TaxiDtos.ChoferBreve chofer = v.chofer == null ? null
                : new TaxiDtos.ChoferBreve(v.chofer.id, v.chofer.nombre, null, v.chofer.avatar);
        return new MiViaje(v.id, v.pedido.folio, v.negocio.nombre, v.estado,
                v.programadoPara != null ? v.programadoPara : v.creado,
                v.origenColonia, v.origenReferencia, v.origenLat, v.origenLng,
                v.destinoColonia, v.destinoReferencia, v.destinoLat, v.destinoLng,
                v.pasajeros, costo, costo != null && v.cobrado == null, chofer, Taxi.de(v.unidad),
                v.canceladoPor, v.motivoCancelacion, estrellas,
                terminado && v.chofer != null && estrellas == null && v.terminado != null && v.terminado.isAfter(limite));
    }
}
