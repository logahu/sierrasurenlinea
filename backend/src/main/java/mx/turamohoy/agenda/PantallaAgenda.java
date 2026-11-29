package mx.turamohoy.agenda;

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
import mx.turamohoy.admin.Usuario;
import mx.turamohoy.catalogo.model.Negocio;

import java.time.Instant;

/** Una pantalla (TV) con la agenda del negocio en solo lectura. Solo se guarda el hash de su token. */
@Entity
@Table(name = "pantalla_agenda")
public class PantallaAgenda extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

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

    /** Cuándo se desactivó; null = activa. */
    public Instant revocada;
}
