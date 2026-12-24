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
import java.time.LocalDate;

/** Un movimiento del día de un chofer: pase de lista, falta, comida, permiso, ocupado, regreso o salida. */
@Entity
@Table(name = "taxi_asistencia")
public class MovimientoAsistencia extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "chofer_id")
    public Usuario chofer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unidad_id")
    public TaxiUnidad unidad;

    @Column(nullable = false)
    public LocalDate fecha;

    @Column(nullable = false, length = 10)
    public String tipo;

    @Column(length = 200)
    public String motivo;

    @Column(nullable = false)
    public Instant hora;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "registrado_por")
    public Usuario registradoPor;

    /** Solo OCUPADO: avisos ya enviados por seguir así (ver {@link OcupadosOlvidados}). */
    @Column(nullable = false)
    public int avisos;
}
