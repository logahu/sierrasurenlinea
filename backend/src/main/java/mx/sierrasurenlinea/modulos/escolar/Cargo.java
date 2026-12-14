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
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Lo que debe un alumno por un concepto: "Colegiatura septiembre 2026". */
@Entity
@Table(name = "escolar_cargo")
public class Cargo extends PanacheEntityBase {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String PAGADO = "PAGADO";
    public static final String CANCELADO = "CANCELADO";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "alumno_id")
    public Alumno alumno;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ciclo_id")
    public CicloEscolar ciclo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "concepto_id")
    public Concepto concepto;

    @Column(nullable = false, length = 120)
    public String descripcion;

    /** Mes que cubre ("2026-09") en los cargos mensuales; vacío en los sueltos. */
    @Column(length = 7)
    public String periodo;

    @Column(nullable = false, precision = 10, scale = 2)
    public BigDecimal monto;

    @Column(nullable = false, precision = 10, scale = 2)
    public BigDecimal descuento = BigDecimal.ZERO;

    @Column(nullable = false, precision = 10, scale = 2)
    public BigDecimal recargo = BigDecimal.ZERO;

    @Column(nullable = false, precision = 10, scale = 2)
    public BigDecimal pagado = BigDecimal.ZERO;

    @Column(nullable = false)
    public LocalDate vence;

    @Column(nullable = false, length = 10)
    public String estado = PENDIENTE;

    @Column(nullable = false)
    public Instant creado = Instant.now();

    @Column(nullable = false)
    public Instant actualizado = Instant.now();

    /** Lo que falta por pagar. */
    public BigDecimal saldo() {
        return CANCELADO.equals(estado) ? BigDecimal.ZERO : monto.subtract(descuento).add(recargo).subtract(pagado);
    }
}
