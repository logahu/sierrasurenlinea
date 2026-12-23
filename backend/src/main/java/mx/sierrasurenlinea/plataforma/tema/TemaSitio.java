package mx.sierrasurenlinea.plataforma.tema;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Qué tema tiene puesto el sitio (una sola fila, id 1). */
@Entity
@Table(name = "tema_sitio")
public class TemaSitio extends PanacheEntityBase {

    /** Por calendario: la temporada activa cuyas fechas incluyen hoy. */
    public static final String AUTOMATICO = "AUTOMATICO";
    /** Una temporada fija, sin importar la fecha. */
    public static final String FIJO = "FIJO";
    /** Una paleta de colores sin época. */
    public static final String PALETA = "PALETA";
    /** Los colores de siempre, sin temporada. */
    public static final String NORMAL = "NORMAL";

    @Id
    public Long id;

    @Column(nullable = false, length = 12)
    public String modo;

    /** Slug de la temporada (FIJO) o de la paleta (PALETA); null en los otros modos. */
    @Column(length = 30)
    public String tema;

    public static TemaSitio actual() {
        TemaSitio t = findById(1L);
        if (t == null) {
            t = new TemaSitio();
            t.id = 1L;
            t.modo = AUTOMATICO;
            t.persist();
        }
        return t;
    }
}
