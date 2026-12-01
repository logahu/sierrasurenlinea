package mx.turamohoy.taxis;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import mx.turamohoy.catalogo.model.Negocio;

import java.time.Instant;
import java.time.LocalTime;

/** Datos propios de un sitio de taxis: su turno (hora local de Miahuatlán). */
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
