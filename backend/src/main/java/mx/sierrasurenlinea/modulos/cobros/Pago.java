package mx.sierrasurenlinea.modulos.cobros;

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
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

/** Un cobro en línea: el anticipo de una cita o un enlace de pago que el negocio manda al cliente. */
@Entity
@Table(name = "pago")
public class Pago extends PanacheEntityBase {

    public static final String ANTICIPO = "ANTICIPO";
    public static final String TRATAMIENTO = "TRATAMIENTO";
    /** Cobro pedido por otro módulo (CobrosEnLinea): origen y origenRef dicen de quién es. */
    public static final String COBRO = "COBRO";

    public static final String PENDIENTE = "PENDIENTE";
    public static final String APROBADO = "APROBADO";
    public static final String VENCIDO = "VENCIDO";
    public static final String CANCELADO = "CANCELADO";
    public static final String REEMBOLSADO = "REEMBOLSADO";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    /** La cita del anticipo. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pedido_id")
    public Pedido pedido;

    /** Va en el enlace público y en external_reference de Mercado Pago. */
    @Column(nullable = false, unique = true, length = 40)
    public String token;

    @Column(nullable = false, length = 12)
    public String tipo;

    @Column(nullable = false, length = 160)
    public String concepto;

    @Column(nullable = false, precision = 10, scale = 2)
    public BigDecimal monto;

    @Column(name = "cliente_nombre", nullable = false, length = 80)
    public String clienteNombre;

    @Column(name = "cliente_telefono", length = 15)
    public String clienteTelefono;

    /** El negocio pidió que este cobro no se ofrezca a meses. */
    @Column(name = "solo_un_pago", nullable = false)
    public boolean soloUnPago;

    @Column(nullable = false, length = 12)
    public String estado = PENDIENTE;

    @Column(name = "mp_preferencia", length = 80)
    public String mpPreferencia;

    @Column(name = "mp_pago_id", length = 30, unique = true)
    public String mpPagoId;

    /** Último estado que dio Mercado Pago (pending, rejected…), para explicarle al cliente. */
    @Column(name = "mp_estado", length = 30)
    public String mpEstado;

    /** «Un pago · tarjeta», «6 meses sin intereses». */
    @Column(length = 60)
    public String forma;

    public Integer cuotas;

    /** Se aprobó después de vencer: la cita ya se había liberado. */
    @Column(nullable = false)
    public boolean tarde;

    @Column(nullable = false)
    public boolean prueba;

    @Column(nullable = false)
    public Instant vence;

    /** Módulo que pidió el cobro (solo tipo COBRO), p. ej. "escolar". */
    @Column(length = 20)
    public String origen;

    /** Identificador del cobro en ese módulo. */
    @Column(name = "origen_ref", length = 60)
    public String origenRef;

    /** Ruta del sitio a la que vuelve el cliente al terminar. */
    @Column(length = 200)
    public String regreso;

    public Instant pagado;

    @Column(nullable = false)
    public Instant creado = Instant.now();

    @Column(nullable = false)
    public Instant actualizado = Instant.now();

    public static Optional<Pago> porToken(String token) {
        return token == null ? Optional.empty() : find("token", token).firstResultOptional();
    }
}
