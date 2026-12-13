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

/** Quién es tutor de quién. El que paga recibe los cobros y, más adelante, las facturas. */
@Entity
@Table(name = "escolar_alumno_tutor")
public class AlumnoTutor extends PanacheEntityBase {

    public static final java.util.List<String> PARENTESCOS = java.util.List.of("MADRE", "PADRE", "TUTOR", "OTRO");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "alumno_id")
    public Alumno alumno;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tutor_id")
    public Tutor tutor;

    @Column(nullable = false, length = 10)
    public String parentesco;

    @Column(nullable = false)
    public boolean paga;
}
