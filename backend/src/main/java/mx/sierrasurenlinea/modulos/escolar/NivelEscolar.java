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
import java.util.Optional;

/** Un nivel que imparte la escuela, con su clave de RVOE y su clave de centro de trabajo (CCT). */
@Entity
@Table(name = "escolar_nivel")
public class NivelEscolar extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    public Nivel nivel;

    /** Reconocimiento de Validez Oficial de Estudios; sin él no hay factura deducible. */
    @Column(length = 30)
    public String rvoe;

    @Column(length = 10)
    public String cct;

    @Column(nullable = false)
    public boolean activo = true;

    @Column(nullable = false)
    public Instant actualizado = Instant.now();

    public static Optional<NivelEscolar> de(Negocio n, Nivel nivel) {
        return find("negocio = ?1 and nivel = ?2", n, nivel).firstResultOptional();
    }
}
