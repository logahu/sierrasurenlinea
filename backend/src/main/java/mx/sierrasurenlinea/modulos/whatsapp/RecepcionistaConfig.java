package mx.sierrasurenlinea.modulos.whatsapp;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;

/** Cómo habla la recepcionista de un negocio y sus reglas propias (tabla {@code recepcionista_config}). */
@Entity
@Table(name = "recepcionista_config")
public class RecepcionistaConfig extends PanacheEntityBase {

    public static final String TU = "TU";
    public static final String USTED = "USTED";
    public static final int MAX_REGLAS = 1500;

    @Id
    @Column(name = "negocio_id")
    public Long negocioId;

    /** TU (cercana) o USTED (formal). */
    @Column(nullable = false, length = 10)
    public String trato = TU;

    /** Reglas propias del negocio; se suman a las generales y no las cambian. Null = ninguna. */
    @Column(length = MAX_REGLAS)
    public String reglas;

    /** La configuración guardada o, si nunca se configuró, la de omisión (sin guardar). */
    public static RecepcionistaConfig de(Negocio n) {
        RecepcionistaConfig c = findById(n.id);
        if (c == null) {
            c = new RecepcionistaConfig();
            c.negocioId = n.id;
        }
        return c;
    }
}
