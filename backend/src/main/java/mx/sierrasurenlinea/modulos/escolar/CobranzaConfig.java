package mx.sierrasurenlinea.modulos.escolar;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;

import java.math.BigDecimal;
import java.time.Instant;

/** Reglas de cobranza de la escuela: día límite de pago y recargo por pagar tarde. */
@Entity
@Table(name = "escolar_cobranza_config")
public class CobranzaConfig extends PanacheEntityBase {

    @Id
    @Column(name = "negocio_id")
    public Long negocioId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    /** Día del mes en que vence la colegiatura (1 a 28). */
    @Column(name = "dia_limite", nullable = false)
    public int diaLimite = 10;

    @Column(name = "recargo_monto", nullable = false, precision = 10, scale = 2)
    public BigDecimal recargoMonto = BigDecimal.ZERO;

    @Column(name = "recargo_porcentaje", nullable = false, precision = 5, scale = 2)
    public BigDecimal recargoPorcentaje = BigDecimal.ZERO;

    @Column(nullable = false)
    public Instant actualizado = Instant.now();

    /** La guardada o, si nunca se configuró, la de fábrica (día 10, sin recargo), sin guardar. */
    public static CobranzaConfig de(Negocio n) {
        CobranzaConfig c = findById(n.id);
        if (c == null) {
            c = new CobranzaConfig();
            c.negocio = n;
            c.negocioId = n.id;
        }
        return c;
    }

    public static CobranzaConfig deOCrear(Negocio n) {
        CobranzaConfig c = findById(n.id);
        if (c == null) {
            c = new CobranzaConfig();
            c.negocio = n;
            c.persist();
        }
        return c;
    }
}
