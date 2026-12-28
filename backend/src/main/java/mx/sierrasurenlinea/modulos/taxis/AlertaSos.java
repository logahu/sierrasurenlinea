package mx.sierrasurenlinea.modulos.taxis;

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
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.math.BigDecimal;
import java.time.Instant;

/** Una alerta SOS de un viaje. La lleva {@link Sos}; no se borra. */
@Entity
@Table(name = "taxi_sos")
public class AlertaSos extends PanacheEntityBase {

    public static final String ACTIVA = "ACTIVA";
    public static final String ATENDIDA = "ATENDIDA";
    /** Quien la activó dijo que está bien. */
    public static final String CANCELADA = "CANCELADA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "viaje_id")
    public Viaje viaje;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    /** {@link MensajeViaje#PASAJERO} o {@link MensajeViaje#CHOFER}. */
    @Column(nullable = false, length = 10)
    public String quien;

    /** Dónde estaba al activarla (o al volver a tocar el botón). */
    @Column(precision = 9, scale = 6)
    public BigDecimal lat;

    @Column(precision = 9, scale = 6)
    public BigDecimal lng;

    @Column(nullable = false, length = 10)
    public String estado = ACTIVA;

    @Column(nullable = false)
    public Instant creada;

    public Instant cerrada;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "atendio_id")
    public Usuario atendio;

    @Column(length = 300)
    public String nota;

    static boolean hayActiva(Viaje v) {
        return count("viaje = ?1 and estado = ?2", v, ACTIVA) > 0;
    }

    static AlertaSos activaDe(Viaje v, String quien) {
        return find("viaje = ?1 and quien = ?2 and estado = ?3", v, quien, ACTIVA).firstResult();
    }
}
