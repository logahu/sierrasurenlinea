package mx.sierrasurenlinea.modulos.agenda;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Cada cuántos días se invita al cliente a volver por un servicio (tabla {@code agenda_retoque}),
 * p. ej. el retoque de pestañas a los 15 días. Un servicio sin renglón no manda aviso.
 */
@Entity
@Table(name = "agenda_retoque")
public class RetoqueDeServicio extends PanacheEntityBase {

    public static final int MIN_DIAS = 7;
    public static final int MAX_DIAS = 365;

    @Id
    @Column(name = "producto_id")
    public Long productoId;

    @Column(nullable = false)
    public int dias;
}
