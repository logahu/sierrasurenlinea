package mx.sierrasurenlinea.modulos.lealtad;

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
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;

import java.time.Instant;

/** Un renglón del libro de lealtad. El saldo es la suma de los que no están cancelados. */
@Entity
@Table(name = "lealtad_movimiento")
public class MovimientoLealtad extends PanacheEntityBase {

    public static final String PUNTOS = "PUNTOS";
    public static final String SELLO = "SELLO";
    public static final String CANJE = "CANJE";
    public static final String GRATIS = "GRATIS";
    public static final String AJUSTE = "AJUSTE";

    public static final String APLICADO = "APLICADO";
    public static final String PENDIENTE = "PENDIENTE";
    public static final String ENTREGADO = "ENTREGADO";
    public static final String CANCELADO = "CANCELADO";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id")
    public Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pedido_id")
    public Pedido pedido;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recompensa_id")
    public Recompensa recompensa;

    @Column(nullable = false, length = 10)
    public String tipo;

    @Column(nullable = false)
    public int puntos;

    @Column(nullable = false)
    public int sellos;

    @Column(nullable = false, length = 10)
    public String estado = APLICADO;

    @Column(length = 200)
    public String detalle;

    /** Quién del panel lo hizo (vacío: el sistema o el cliente). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    public Usuario usuario;

    @Column(nullable = false)
    public Instant creado = Instant.now();

    @Column(nullable = false)
    public Instant actualizado = Instant.now();
}
