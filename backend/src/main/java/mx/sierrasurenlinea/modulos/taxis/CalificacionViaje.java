package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.time.Instant;

/** Las estrellas (1 a 5) que el pasajero le puso a un viaje terminado. */
@Entity
@Table(name = "taxi_calificacion")
public class CalificacionViaje extends PanacheEntityBase {

    @Id
    @Column(name = "viaje_id")
    public Long id;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "viaje_id")
    public Viaje viaje;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "chofer_id")
    public Usuario chofer;

    @Column(nullable = false)
    public int estrellas;

    @Column(length = 300)
    public String comentario;

    @Column(nullable = false)
    public Instant creado = Instant.now();
}
