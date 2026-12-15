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
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Asistencia de un alumno (su inscripción del ciclo) en un día. */
@Entity
@Table(name = "escolar_asistencia")
public class AsistenciaEscolar extends PanacheEntityBase {

    public static final String PRESENTE = "PRESENTE";
    public static final String FALTA = "FALTA";
    public static final String RETARDO = "RETARDO";
    public static final String JUSTIFICADA = "JUSTIFICADA";
    public static final List<String> ESTADOS = List.of(PRESENTE, FALTA, RETARDO, JUSTIFICADA);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "inscripcion_id")
    public Inscripcion inscripcion;

    @Column(nullable = false)
    public LocalDate fecha;

    @Column(nullable = false, length = 12)
    public String estado;

    @Column(length = 120)
    public String nota;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    public Usuario usuario;

    @Column(nullable = false)
    public Instant actualizado = Instant.now();
}
