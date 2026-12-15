package mx.sierrasurenlinea.modulos.escolar;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;

import java.time.Instant;
import java.util.List;

/** Materia que se imparte en un grado de un nivel: "Matemáticas" de 3.º de primaria. */
@Entity
@Table(name = "escolar_materia")
public class Materia extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    public Nivel nivel;

    @Column(nullable = false)
    public int grado;

    @Column(nullable = false, length = 60)
    public String nombre;

    /** Posición en la boleta. */
    @Column(nullable = false)
    public int orden;

    @Column(nullable = false)
    public boolean activa = true;

    @Column(nullable = false)
    public Instant creado = Instant.now();

    /** Las materias activas del grado de un grupo, en el orden de la boleta. */
    public static List<Materia> delGrupo(Grupo g) {
        return list("negocio = ?1 and nivel = ?2 and grado = ?3 and activa = true order by orden, nombre",
                g.negocio, g.nivel, g.grado);
    }
}
