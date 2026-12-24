package mx.sierrasurenlinea.plataforma.pantallas;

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

import java.time.Instant;

/** Una TV que muestra la agenda o la base de un negocio, en solo lectura. Solo se guarda el hash de su enlace. */
@Entity
@Table(name = "pantalla_tv")
public class PantallaTv extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    /** Qué muestra: {@code Modulo.AGENDA} o {@code Modulo.TAXIS}. */
    @Column(nullable = false, length = 20)
    public String modulo;

    /** «TV de recepción». */
    @Column(nullable = false, length = 60)
    public String nombre;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    public String tokenHash;

    @Column(nullable = false)
    public Instant creado;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "creado_por")
    public Usuario creadoPor;

    @Column(name = "ultimo_uso")
    public Instant ultimoUso;

    /** Cuándo se canceló; null = activa. */
    public Instant cancelada;
}
