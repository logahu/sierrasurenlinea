package mx.sierrasurenlinea.modulos.escolar;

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
import java.util.Optional;

/** Beca de un alumno en un ciclo: porcentaje de descuento sobre la colegiatura. */
@Entity
@Table(name = "escolar_beca")
public class Beca extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "alumno_id")
    public Alumno alumno;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ciclo_id")
    public CicloEscolar ciclo;

    @Column(nullable = false, precision = 5, scale = 2)
    public BigDecimal porcentaje;

    @Column(length = 120)
    public String motivo;

    @Column(nullable = false)
    public Instant creado = Instant.now();

    public static Optional<Beca> de(Alumno a, CicloEscolar c) {
        return find("alumno = ?1 and ciclo = ?2", a, c).firstResultOptional();
    }
}
