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

import java.time.LocalDate;
import java.util.List;

/** Periodo de evaluación de un ciclo ("1er trimestre"). Cerrado = ya no se capturan calificaciones. */
@Entity
@Table(name = "escolar_periodo")
public class PeriodoEscolar extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ciclo_id")
    public CicloEscolar ciclo;

    @Column(nullable = false, length = 40)
    public String nombre;

    @Column(nullable = false)
    public int orden;

    @Column(nullable = false)
    public LocalDate inicio;

    @Column(nullable = false)
    public LocalDate fin;

    @Column(nullable = false)
    public boolean cerrado;

    public static List<PeriodoEscolar> delCiclo(CicloEscolar c) {
        return list("ciclo = ?1 order by orden, inicio", c);
    }
}
