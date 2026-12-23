package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.List;

/** El lugar de un chofer en el rol de turnos de su sitio (ver {@link RolDeTurnos}). */
@Entity
@Table(name = "taxi_rol")
public class LugarEnRol extends PanacheEntityBase {

    @Id
    @Column(name = "chofer_id")
    public Long choferId;

    @Column(name = "negocio_id", nullable = false)
    public Long negocioId;

    /** Menor = más adelante. Los números no son seguidos. */
    @Column(nullable = false)
    public long orden;

    @Column(nullable = false)
    public Instant entro;

    /** La fila del sitio, del primero al último. */
    static List<LugarEnRol> fila(Long negocioId) {
        return list("negocioId = ?1 order by orden, choferId", negocioId);
    }
}
