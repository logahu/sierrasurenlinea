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
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.time.Instant;

/** Un grupo (y una materia, o todas) que tiene a su cargo un maestro. */
@Entity
@Table(name = "escolar_asignacion")
public class Asignacion extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id")
    public Usuario maestro;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "grupo_id")
    public Grupo grupo;

    /** Vacía = todas las materias del grupo (titular). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "materia_id")
    public Materia materia;

    @Column(nullable = false)
    public Instant creado = Instant.now();

    /** ¿El maestro tiene el grupo (con cualquier materia)? */
    static boolean tieneGrupo(Usuario maestro, Grupo g) {
        return count("maestro = ?1 and grupo = ?2", maestro, g) > 0;
    }

    /** ¿El maestro da esa materia en el grupo (o es su titular)? */
    static boolean daMateria(Usuario maestro, Grupo g, Long materiaId) {
        return count("maestro = ?1 and grupo = ?2 and (materia is null or materia.id = ?3)", maestro, g, materiaId) > 0;
    }
}
