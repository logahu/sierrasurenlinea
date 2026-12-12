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
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;

import java.time.Instant;

/** Una unidad (taxi) del sitio. */
@Entity
@Table(name = "taxi_unidad")
public class TaxiUnidad extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    /** Número económico, único en el sitio. */
    @Column(nullable = false, length = 10)
    public String numero;

    @Column(length = 12)
    public String placas;

    @Column(length = 60)
    public String modelo;

    @Column(length = 30)
    public String color;

    /** Chofer de base de la unidad; el del día puede ser otro. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "titular_id")
    public Usuario titular;

    @Column(nullable = false)
    public boolean activa = true;

    @Column(nullable = false)
    public Instant creado = Instant.now();

    /** «Unidad 12 (ABC-123-A)». */
    public String etiqueta() {
        return "Unidad " + numero + (placas == null ? "" : " (" + placas + ")");
    }
}
