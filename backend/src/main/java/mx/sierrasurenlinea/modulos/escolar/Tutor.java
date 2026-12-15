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
import mx.sierrasurenlinea.plataforma.clientes.Cliente;

import java.time.Instant;
import java.util.Optional;

/** Madre, padre o tutor. Se identifica por su teléfono dentro de la escuela. */
@Entity
@Table(name = "escolar_tutor")
public class Tutor extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @Column(nullable = false, length = 80)
    public String nombre;

    /** Solo dígitos, con lada de país (como el WhatsApp de los negocios). */
    @Column(nullable = false, length = 20)
    public String telefono;

    @Column(length = 120)
    public String correo;

    @Column(nullable = false)
    public Instant creado = Instant.now();

    /** Su cuenta del sitio, una vez que se ligó con el código de invitación; con ella entra al portal de padres. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cliente_id")
    public Cliente cliente;

    /** Huella (SHA-256) del código de invitación vigente; null si no hay. */
    @Column(name = "codigo_hash", length = 64)
    public String codigoHash;

    @Column(name = "codigo_vence")
    public Instant codigoVence;

    /** Cuándo se ligó a su cuenta. */
    public Instant vinculado;

    public static Optional<Tutor> porTelefono(Negocio n, String telefono) {
        return find("negocio = ?1 and telefono = ?2", n, telefono).firstResultOptional();
    }
}
