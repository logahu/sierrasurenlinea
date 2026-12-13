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

import java.time.Instant;
import java.util.Optional;

/** Un alumno en un grupo durante un ciclo. Hay a lo más una por alumno y ciclo. */
@Entity
@Table(name = "escolar_inscripcion")
public class Inscripcion extends PanacheEntityBase {

    public static final String INSCRITO = "INSCRITO";
    public static final String BAJA = "BAJA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "alumno_id")
    public Alumno alumno;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ciclo_id")
    public CicloEscolar ciclo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "grupo_id")
    public Grupo grupo;

    @Column(nullable = false, length = 10)
    public String estado = INSCRITO;

    @Column(nullable = false)
    public Instant creado = Instant.now();

    @Column(nullable = false)
    public Instant actualizado = Instant.now();

    public static Optional<Inscripcion> de(Alumno a, CicloEscolar c) {
        return find("alumno = ?1 and ciclo = ?2", a, c).firstResultOptional();
    }

    /** Alumnos inscritos (no dados de baja) en el grupo. */
    public static long inscritosEn(Grupo g) {
        return count("grupo = ?1 and estado = ?2", g, INSCRITO);
    }
}
