package mx.sierrasurenlinea.modulos.lealtad;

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

/** Programa de lealtad de un negocio: se activa o desactiva, con sellos (servicio gratis) y puntos (premios). */
@Entity
@Table(name = "negocio_lealtad")
public class NegocioLealtad extends PanacheEntityBase {

    @Id
    @Column(name = "negocio_id")
    public Long negocioId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    /** Apagado: no se ganan puntos ni sellos y no se canjea; lo ganado se conserva. */
    @Column(nullable = false)
    public boolean activo;

    @Column(name = "sellos_activo", nullable = false)
    public boolean sellosActivo = true;

    /** Servicios para ganar uno gratis (10: el 11.º es gratis). */
    @Column(name = "sellos_meta", nullable = false)
    public int sellosMeta = 10;

    /** Lo más que cubre el servicio gratis (vacío = completo). */
    @Column(name = "gratis_tope", precision = 10, scale = 2)
    public BigDecimal gratisTope;

    @Column(name = "puntos_activo", nullable = false)
    public boolean puntosActivo = true;

    /** 1 punto por cada N pesos del servicio. */
    @Column(name = "pesos_por_punto", nullable = false)
    public int pesosPorPunto = 10;

    @Column(length = 600)
    public String terminos;

    @Column(nullable = false)
    public Instant actualizado = Instant.now();

    /** La configuración guardada o, si nunca se configuró, una apagada (sin guardar). */
    public static NegocioLealtad de(Negocio n) {
        NegocioLealtad l = findById(n.id);
        if (l == null) {
            l = new NegocioLealtad();
            l.negocio = n;
            l.negocioId = n.id;
        }
        return l;
    }

    public static NegocioLealtad deOCrear(Negocio n) {
        NegocioLealtad l = findById(n.id);
        if (l == null) {
            l = new NegocioLealtad();
            l.negocio = n;
            l.persist();
        }
        return l;
    }

    public boolean daSellos() {
        return activo && sellosActivo;
    }

    public boolean daPuntos() {
        return activo && puntosActivo;
    }

    /** Puntos que gana un servicio de este monto. */
    public int puntosPor(BigDecimal monto) {
        if (!daPuntos() || monto == null || monto.signum() <= 0) {
            return 0;
        }
        return monto.divideToIntegralValue(BigDecimal.valueOf(pesosPorPunto)).intValue();
    }
}
