package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import mx.sierrasurenlinea.plataforma.comun.Ubicacion;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Recorrido de cada viaje, para la seguridad de chofer y pasajero (sobre todo en viajes largos y de
 * noche). Se anota con la ubicación que ya manda el celular del chofer mientras el viaje tiene chofer:
 * primero el camino a recoger al pasajero y luego el trayecto a bordo.
 *
 * <p>Para no llenar la base de datos, un punto nuevo se guarda solo si el taxi se movió al menos
 * {@link #METROS_MINIMOS} y pasaron {@link #CADA} desde el anterior (o si pasó {@link #CADA_PARADO} aunque
 * no se haya movido, y siempre al subir el pasajero). Las lecturas con más de {@link #PRECISION_MAXIMA}
 * metros de error no se guardan. Un viaje de una hora queda en unos 180 puntos.
 */
@ApplicationScoped
public class RutaDelViaje {

    static final Duration CADA = Duration.ofSeconds(15);
    /** Con un SOS activo se guarda cada lectura, hasta una cada 5 s, aunque el taxi no se mueva. */
    static final Duration CADA_CON_SOS = Duration.ofSeconds(5);
    static final Duration CADA_PARADO = Duration.ofMinutes(2);
    static final double METROS_MINIMOS = 25;
    static final int PRECISION_MAXIMA = 150;
    /** Tope por viaje: unas 8 horas a un punto cada 15 s. */
    static final long MAXIMO_POR_VIAJE = 2_000;
    /** Igual que los datos de los viajes sin cuenta. */
    static final Duration CONSERVAR = Duration.ofDays(90);

    /** Un punto de la ruta, para el mapa. */
    public record Punto(BigDecimal lat, BigDecimal lng, Instant registrado, boolean aBordo) {
    }

    /**
     * La ruta de un viaje: sus puntos en orden y lo que recorrió a bordo, en km sumando tramo por tramo
     * (null sin puntos a bordo).
     */
    public record Ruta(Long viajeId, String folio, String estado, BigDecimal origenLat, BigDecimal origenLng,
                       BigDecimal destinoLat, BigDecimal destinoLng, List<Punto> puntos, Double kmABordo) {
    }

    /** Anota la ubicación del chofer en su viaje en curso, si toca. Devuelve si la guardó. */
    static boolean anotar(Viaje v, Ubicacion p, Integer precision, Instant ahora) {
        if (v == null || p == null || !Viaje.CON_CHOFER.contains(v.estado)) {
            return false;
        }
        if (precision != null && precision > PRECISION_MAXIMA) {
            return false;
        }
        boolean aBordo = Viaje.A_BORDO.equals(v.estado);
        PuntoDeRuta ultimo = PuntoDeRuta.<PuntoDeRuta>find("viaje = ?1 order by registrado desc, id desc", v)
                .firstResult();
        if (ultimo != null && ultimo.aBordo == aBordo && AlertaSos.hayActiva(v)) {
            if (Duration.between(ultimo.registrado, ahora).compareTo(CADA_CON_SOS) < 0) {
                return false;
            }
        } else if (ultimo != null && ultimo.aBordo == aBordo) {
            Duration desde = Duration.between(ultimo.registrado, ahora);
            double metros = Geo.km(ultimo.lat, ultimo.lng, p.lat(), p.lng()) * 1000;
            boolean seMovio = metros >= METROS_MINIMOS && desde.compareTo(CADA) >= 0;
            if (!seMovio && desde.compareTo(CADA_PARADO) < 0) {
                return false;
            }
        }
        if (PuntoDeRuta.count("viaje", v) >= MAXIMO_POR_VIAJE) {
            return false;
        }
        PuntoDeRuta x = new PuntoDeRuta();
        x.viaje = v;
        x.lat = p.lat();
        x.lng = p.lng();
        x.precision = precision;
        x.aBordo = aBordo;
        x.registrado = ahora;
        x.persist();
        return true;
    }

    /** La ruta del viaje, del más viejo al más nuevo. */
    public Ruta de(Viaje v) {
        List<Punto> puntos = PuntoDeRuta.<PuntoDeRuta>find("viaje = ?1 order by registrado, id", v).list().stream()
                .map(x -> new Punto(x.lat, x.lng, x.registrado, x.aBordo)).toList();
        double km = 0;
        Punto antes = null;
        for (Punto x : puntos) {
            if (x.aBordo() && antes != null && antes.aBordo()) {
                km += Geo.km(antes.lat(), antes.lng(), x.lat(), x.lng());
            }
            antes = x;
        }
        boolean hayABordo = puntos.stream().anyMatch(Punto::aBordo);
        return new Ruta(v.id, v.pedido.folio, v.estado, v.origenLat, v.origenLng, v.destinoLat, v.destinoLng,
                puntos, hayABordo ? Geo.redondo(km) : null);
    }

    /** Borra los puntos de un viaje (al olvidar los datos de un viaje sin cuenta). */
    static void borrar(Viaje v) {
        PuntoDeRuta.delete("viaje", v);
    }

    @Scheduled(cron = "0 40 3 * * ?", timeZone = "America/Mexico_City", identity = "taxis-rutas",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void olvidar() {
        olvidar(Instant.now());
    }

    /** Borra los puntos de hace más de 90 días. Devuelve cuántos. */
    @Transactional
    long olvidar(Instant ahora) {
        return PuntoDeRuta.delete("registrado < ?1", ahora.minus(CONSERVAR));
    }
}
