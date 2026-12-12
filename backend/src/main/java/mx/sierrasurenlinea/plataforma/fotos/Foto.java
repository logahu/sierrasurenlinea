package mx.sierrasurenlinea.plataforma.fotos;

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

import java.time.Instant;

/**
 * Una foto subida a R2. Al borrarla se elimina el archivo (libera espacio) pero el
 * registro se queda con la fecha y quién la borró.
 */
@Entity
@Table(name = "foto")
public class Foto extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @Column(nullable = false, length = 300, unique = true)
    public String clave;

    @Column(nullable = false, length = 500)
    public String url;

    @Column(nullable = false, length = 30)
    public String tipo;

    @Column(nullable = false)
    public long bytes;

    @Column(nullable = false)
    public Instant subida;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subida_por")
    public Usuario subidaPor;

    public Instant borrada;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "borrada_por")
    public Usuario borradaPor;
}
