package mx.sierrasurenlinea.modulos.lealtad;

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

/** Premio que el cliente canjea con puntos: una taza, plumas, una mochila personalizada… */
@Entity
@Table(name = "lealtad_recompensa")
public class Recompensa extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @Column(nullable = false, length = 80)
    public String nombre;

    @Column(length = 300)
    public String descripcion;

    @Column(nullable = false)
    public int puntos;

    /** Cuántos quedan; vacío = sin límite. */
    public Integer existencias;

    @Column(name = "foto_url", length = 500)
    public String fotoUrl;

    @Column(nullable = false)
    public boolean activa = true;

    @Column(nullable = false)
    public int orden;

    @Column(nullable = false)
    public Instant creado = Instant.now();

    public boolean agotada() {
        return existencias != null && existencias <= 0;
    }
}
