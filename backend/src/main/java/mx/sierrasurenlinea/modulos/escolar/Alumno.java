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
import java.time.LocalDate;

/** Alumno de una escuela. Solo se guardan los datos que se necesitan para inscribir y facturar. */
@Entity
@Table(name = "escolar_alumno")
public class Alumno extends PanacheEntityBase {

    public static final String ACTIVO = "ACTIVO";
    public static final String BAJA = "BAJA";
    public static final String EGRESADO = "EGRESADO";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @Column(nullable = false, length = 60)
    public String nombre;

    @Column(name = "apellido_paterno", nullable = false, length = 40)
    public String apellidoPaterno;

    @Column(name = "apellido_materno", length = 40)
    public String apellidoMaterno;

    @Column(nullable = false, length = 18)
    public String curp;

    @Column(name = "fecha_nacimiento", nullable = false)
    public LocalDate fechaNacimiento;

    @Column(nullable = false, length = 10)
    public String estado = ACTIVO;

    @Column(nullable = false)
    public Instant creado = Instant.now();

    @Column(nullable = false)
    public Instant actualizado = Instant.now();

    /** "Juan Pérez López", como se escribe en la boleta. */
    public String nombreCompleto() {
        return nombre + " " + apellidoPaterno + (apellidoMaterno == null ? "" : " " + apellidoMaterno);
    }
}
