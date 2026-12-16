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
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Lo que un tutor quiso pagar desde el portal: qué cargos y cuánto. El cobro vive en el módulo de
 * cobros (Mercado Pago) con el mismo token; al aprobarse se convierte en un recibo de la escuela.
 */
@Entity
@Table(name = "escolar_pago_en_linea")
public class PagoEnLineaEscolar extends PanacheEntityBase {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String APLICADO = "APLICADO";
    public static final String CANCELADO = "CANCELADO";
    public static final String REEMBOLSADO = "REEMBOLSADO";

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
    @JoinColumn(name = "tutor_id")
    public Tutor tutor;

    @Column(nullable = false, unique = true, length = 40)
    public String token;

    /** Ids de los cargos elegidos, separados por coma, en el orden en que se pagan. */
    @Column(nullable = false, length = 400)
    public String cargos;

    @Column(nullable = false, precision = 10, scale = 2)
    public BigDecimal monto;

    @Column(nullable = false, length = 12)
    public String estado = PENDIENTE;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pago_id")
    public PagoEscolar pago;

    @Column(nullable = false, precision = 10, scale = 2)
    public BigDecimal diferencia = BigDecimal.ZERO;

    @Column(nullable = false)
    public Instant creado = Instant.now();

    public Instant aplicado;

    public List<Long> idsDeCargos() {
        return cargos.isBlank() ? List.of() : Arrays.stream(cargos.split(",")).map(Long::valueOf).toList();
    }

    public void conCargos(List<Long> ids) {
        cargos = ids.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    public static Optional<PagoEnLineaEscolar> porToken(String token) {
        return find("token", token).firstResultOptional();
    }
}
