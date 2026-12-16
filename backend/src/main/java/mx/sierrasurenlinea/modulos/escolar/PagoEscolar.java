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
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Pago recibido en caja, con su folio de recibo. */
@Entity
@Table(name = "escolar_pago")
public class PagoEscolar extends PanacheEntityBase {

    public static final String APLICADO = "APLICADO";
    public static final String CANCELADO = "CANCELADO";
    /** Las que se registran en caja. */
    public static final java.util.List<String> FORMAS = java.util.List.of("EFECTIVO", "TRANSFERENCIA", "TARJETA", "CHEQUE");
    /** Pagado por el tutor desde el portal de padres (Mercado Pago); no se captura en caja. */
    public static final String EN_LINEA = "EN_LINEA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "alumno_id")
    public Alumno alumno;

    @Column(nullable = false)
    public int folio;

    @Column(nullable = false, precision = 10, scale = 2)
    public BigDecimal monto;

    @Column(nullable = false, length = 15)
    public String forma;

    @Column(length = 60)
    public String referencia;

    @Column(nullable = false)
    public LocalDate fecha;

    @Column(nullable = false, length = 10)
    public String estado = APLICADO;

    @Column(name = "motivo_cancelacion", length = 200)
    public String motivoCancelacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    public Usuario usuario;

    @Column(nullable = false)
    public Instant creado = Instant.now();
}
