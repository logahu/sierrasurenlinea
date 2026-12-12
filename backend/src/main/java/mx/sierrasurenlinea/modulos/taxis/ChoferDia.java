package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.io.Serializable;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/** Quién maneja una unidad en un día. Hay rotación: no siempre es el titular. */
@Entity
@Table(name = "taxi_chofer_dia")
public class ChoferDia extends PanacheEntityBase {

    @Embeddable
    public static class Llave implements Serializable {
        @Column(name = "unidad_id")
        public Long unidadId;

        @Column(name = "fecha")
        public LocalDate fecha;

        public Llave() {
        }

        public Llave(Long unidadId, LocalDate fecha) {
            this.unidadId = unidadId;
            this.fecha = fecha;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Llave l && Objects.equals(unidadId, l.unidadId) && Objects.equals(fecha, l.fecha);
        }

        @Override
        public int hashCode() {
            return Objects.hash(unidadId, fecha);
        }
    }

    @EmbeddedId
    public Llave llave;

    @MapsId("unidadId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidad_id")
    public TaxiUnidad unidad;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "chofer_id")
    public Usuario chofer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asignado_por")
    public Usuario asignadoPor;

    @Column(nullable = false)
    public Instant actualizado = Instant.now();
}
