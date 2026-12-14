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

import java.math.BigDecimal;
import java.time.Instant;

/** Algo que cobra la escuela: colegiatura de primaria, inscripción, uniforme… */
@Entity
@Table(name = "escolar_concepto")
public class Concepto extends PanacheEntityBase {

    public static final String COLEGIATURA = "COLEGIATURA";
    public static final java.util.List<String> TIPOS = java.util.List.of(COLEGIATURA, "INSCRIPCION", "REINSCRIPCION", "OTRO");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @Column(nullable = false, length = 80)
    public String nombre;

    @Column(nullable = false, length = 15)
    public String tipo;

    /** Vacío = aplica a todos los niveles. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    public Nivel nivel;

    @Column(nullable = false, precision = 10, scale = 2)
    public BigDecimal monto;

    @Column(nullable = false)
    public boolean activo = true;

    @Column(nullable = false)
    public Instant creado = Instant.now();

    public boolean esColegiatura() {
        return COLEGIATURA.equals(tipo);
    }
}
