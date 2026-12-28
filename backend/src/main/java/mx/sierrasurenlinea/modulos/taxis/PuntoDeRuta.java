package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

/** Un punto del recorrido de un viaje. Lo anota {@link RutaDelViaje}; se borra a los 90 días. */
@Entity
@Table(name = "taxi_viaje_punto")
public class PuntoDeRuta extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "viaje_id")
    public Viaje viaje;

    @Column(nullable = false, precision = 9, scale = 6)
    public BigDecimal lat;

    @Column(nullable = false, precision = 9, scale = 6)
    public BigDecimal lng;

    @Column(name = "precision_m")
    public Integer precision;

    /** false: camino a recoger al pasajero; true: con el pasajero a bordo. */
    @Column(name = "a_bordo", nullable = false)
    public boolean aBordo;

    @Column(nullable = false)
    public Instant registrado;
}
