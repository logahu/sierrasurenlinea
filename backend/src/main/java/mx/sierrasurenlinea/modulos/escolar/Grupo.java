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

/** Grupo de un ciclo: "Primaria 3.º A". */
@Entity
@Table(name = "escolar_grupo")
public class Grupo extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ciclo_id")
    public CicloEscolar ciclo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    public Nivel nivel;

    @Column(nullable = false)
    public int grado;

    @Column(nullable = false, length = 10)
    public String nombre;

    /** Lugares del grupo; vacío = sin límite. */
    public Integer cupo;

    @Column(nullable = false)
    public boolean activo = true;

    /** "Primaria 3.º A". */
    public String etiqueta() {
        return nivel.nombre + " " + grado + ".º " + nombre;
    }
}
