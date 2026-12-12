package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.time.Instant;
import java.time.LocalDate;

/** Ficha del chofer. La cuenta para entrar es un {@link Usuario} con rol CHOFER. */
@Entity
@Table(name = "taxi_chofer")
public class TaxiChofer extends PanacheEntityBase {

    @Id
    @Column(name = "usuario_id")
    public Long usuarioId;

    @Column(length = 30)
    public String licencia;

    @Column(name = "licencia_vence")
    public LocalDate licenciaVence;

    @Column(length = 300)
    public String notas;

    @Column(nullable = false)
    public Instant actualizado = Instant.now();

    /** La ficha guardada o una nueva (ya guardada). */
    public static TaxiChofer de(Usuario u) {
        TaxiChofer f = findById(u.id);
        if (f == null) {
            f = new TaxiChofer();
            f.usuarioId = u.id;
            f.persist();
        }
        return f;
    }
}
