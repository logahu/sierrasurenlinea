package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;

import java.time.Instant;
import java.time.LocalTime;

/**
 * Datos propios de un sitio de taxis: su turno (hora local de Miahuatlán) y si sus taxis libres
 * aparecen en el mapa del pasajero.
 */
@Entity
@Table(name = "taxi_sitio")
public class TaxiSitio extends PanacheEntityBase {

    public static final LocalTime INICIO = LocalTime.of(6, 0);
    public static final LocalTime FIN = LocalTime.of(22, 0);

    @Id
    @Column(name = "negocio_id")
    public Long negocioId;

    @Column(name = "turno_inicio", nullable = false)
    public LocalTime turnoInicio = INICIO;

    @Column(name = "turno_fin", nullable = false)
    public LocalTime turnoFin = FIN;

    /** Sus taxis libres aparecen (en ubicación aproximada) en el mapa del pasajero. Solo lo cambia el administrador. */
    @Column(name = "mapa_pasajero", nullable = false)
    public boolean mapaPasajero;

    /** Segundos para contestar un viaje antes de pasar al siguiente del rol, si el sitio no los cambia. */
    static final int SEGUNDOS = 30;

    /** Los viajes se ofrecen por turno (ver {@link RolDeTurnos}); apagado, los toma cualquier chofer libre. */
    @Column(name = "rol_turnos", nullable = false)
    public boolean rolTurnos;

    @Column(name = "rol_segundos", nullable = false)
    public int rolSegundos = SEGUNDOS;

    @Column(nullable = false)
    public Instant actualizado = Instant.now();

    /** La del sitio o, si no existe aún, una nueva con el turno de 6:00 a 22:00 (ya guardada). */
    public static TaxiSitio de(Negocio n) {
        TaxiSitio t = findById(n.id);
        if (t == null) {
            t = new TaxiSitio();
            t.negocioId = n.id;
            t.persist();
        }
        return t;
    }
}
