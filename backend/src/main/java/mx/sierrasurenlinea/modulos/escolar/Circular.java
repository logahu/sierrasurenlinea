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
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.time.Instant;
import java.util.List;

/** Aviso de la escuela a toda la escuela, a un nivel, a un grupo o a un alumno. */
@Entity
@Table(name = "escolar_circular")
public class Circular extends PanacheEntityBase {

    public static final String ESCUELA = "ESCUELA";
    public static final String NIVEL = "NIVEL";
    public static final String GRUPO = "GRUPO";
    public static final String ALUMNO = "ALUMNO";
    public static final List<String> ALCANCES = List.of(ESCUELA, NIVEL, GRUPO, ALUMNO);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @Column(nullable = false, length = 120)
    public String titulo;

    @Column(nullable = false, length = 4000)
    public String cuerpo;

    @Column(nullable = false, length = 10)
    public String alcance;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    public Nivel nivel;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "grupo_id")
    public Grupo grupo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "alumno_id")
    public Alumno alumno;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    public Usuario usuario;

    @Column(nullable = false)
    public Instant publicada = Instant.now();

    /** Si se retiró, ya no la ven los padres. */
    public Instant retirada;

    /** "Toda la escuela", "Primaria", "Primaria 3.º A", "Ana Pérez López". */
    public String destino() {
        return switch (alcance) {
            case NIVEL -> nivel.nombre;
            case GRUPO -> grupo.etiqueta();
            case ALUMNO -> alumno.nombreCompleto();
            default -> "Toda la escuela";
        };
    }
}
