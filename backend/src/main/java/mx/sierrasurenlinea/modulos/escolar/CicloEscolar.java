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
import java.util.Optional;

/** Ciclo escolar de una escuela (2026-2027). Solo uno es el actual. */
@Entity
@Table(name = "escolar_ciclo")
public class CicloEscolar extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @Column(nullable = false, length = 20)
    public String nombre;

    @Column(nullable = false)
    public LocalDate inicio;

    @Column(nullable = false)
    public LocalDate fin;

    @Column(nullable = false)
    public boolean actual;

    @Column(nullable = false)
    public Instant creado = Instant.now();

    public static Optional<CicloEscolar> actualDe(Negocio n) {
        return find("negocio = ?1 and actual = true", n).firstResultOptional();
    }
}
