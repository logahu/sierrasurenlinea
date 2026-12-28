package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

/** La última ubicación que mandó el celular del chofer. El recorrido de cada viaje va en {@link RutaDelViaje}. */
@Entity
@Table(name = "taxi_ubicacion")
public class UbicacionChofer extends PanacheEntityBase {

    /** Más vieja que esto ya no cuenta para el tiempo de espera ni para «el taxi viene aquí». */
    public static final Duration VIGENTE = Duration.ofMinutes(3);
    /** En el mapa de la base se muestra (en gris) hasta esta edad. */
    public static final Duration EN_MAPA = Duration.ofMinutes(30);

    @Id
    @Column(name = "chofer_id")
    public Long choferId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @Column(nullable = false, precision = 9, scale = 6)
    public BigDecimal lat;

    @Column(nullable = false, precision = 9, scale = 6)
    public BigDecimal lng;

    @Column(name = "precision_m")
    public Integer precision;

    public Integer rumbo;

    @Column(precision = 6, scale = 2)
    public BigDecimal velocidad;

    @Column(nullable = false)
    public Instant actualizado;

    /** La mandó la app Android; si no, el navegador. */
    @Column(name = "desde_app", nullable = false)
    public boolean desdeApp;

    /** Sin noticias de la app en este tiempo, el navegador vuelve a mandar la ubicación. */
    static final Duration TURNO_DE_LA_APP = Duration.ofSeconds(60);

    /** La app la está mandando ahora: la del navegador se ignora, para que el taxi no brinque en el mapa. */
    boolean laMandaLaApp(Instant ahora) {
        return desdeApp && actualizado.isAfter(ahora.minus(TURNO_DE_LA_APP));
    }

    public boolean vigente(Instant ahora) {
        return actualizado.isAfter(ahora.minus(VIGENTE));
    }

    /** Deja de mostrarse (comida, permiso, fin de turno o el chofer dejó de compartir). */
    static void borrar(Long choferId) {
        deleteById(choferId);
    }
}
