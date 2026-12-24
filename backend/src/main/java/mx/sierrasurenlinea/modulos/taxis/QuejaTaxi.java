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
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.time.Instant;
import java.util.List;

/** Queja o sugerencia de un pasajero con cuenta, con folio y respuesta del presidente del sitio. */
@Entity
@Table(name = "taxi_queja")
public class QuejaTaxi extends PanacheEntityBase {

    public static final List<String> TIPOS = List.of("QUEJA", "SUGERENCIA");
    public static final List<String> ASUNTOS = List.of("TRATO", "MANEJO", "TARIFA", "UNIDAD", "DEMORA", "OTRO");
    public static final String NUEVA = "NUEVA";
    public static final String EN_REVISION = "EN_REVISION";
    public static final String RESUELTA = "RESUELTA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    /** null si después borró su cuenta. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cliente_id")
    public Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "viaje_id")
    public Viaje viaje;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "chofer_id")
    public Usuario chofer;

    @Column(nullable = false, length = 12)
    public String tipo;

    @Column(nullable = false, length = 12)
    public String asunto;

    @Column(nullable = false, length = 1000)
    public String texto;

    @Column(nullable = false, length = 12)
    public String estado = NUEVA;

    @Column(length = 500)
    public String respuesta;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "respondio_id")
    public Usuario respondio;

    /** La mandó un cliente probador. */
    @Column(nullable = false)
    public boolean prueba;

    @Column(nullable = false)
    public Instant creado = Instant.now();

    @Column(nullable = false)
    public Instant actualizado = Instant.now();

    public String folio() {
        return "Q-" + String.format("%05d", id);
    }
}
