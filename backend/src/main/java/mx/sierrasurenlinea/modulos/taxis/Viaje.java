package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Un viaje en taxi. Comparte el id con su {@link Pedido} (modo TAXI), que es lo que ve el cliente en
 * «Mis pedidos» y lo que suma al programa de lealtad.
 */
@Entity
@Table(name = "taxi_viaje")
public class Viaje extends PanacheEntityBase {

    /** Espera su hora (viaje programado); 20 min antes se activa. */
    public static final String PROGRAMADO = "PROGRAMADO";
    public static final String SOLICITADO = "SOLICITADO";
    public static final String ASIGNADO = "ASIGNADO";
    public static final String LLEGO = "LLEGO";
    public static final String A_BORDO = "A_BORDO";
    public static final String TERMINADO = "TERMINADO";
    public static final String CANCELADO = "CANCELADO";

    /** En curso: todavía no termina ni se cancela. */
    public static final List<String> ACTIVOS = List.of(SOLICITADO, ASIGNADO, LLEGO, A_BORDO);
    /** Con chofer y sin terminar: el chofer no puede tomar otro ni salir a comer. */
    public static final List<String> CON_CHOFER = List.of(ASIGNADO, LLEGO, A_BORDO);

    @Id
    @Column(name = "pedido_id")
    public Long id;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_id")
    public Pedido pedido;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @Column(nullable = false, length = 12)
    public String estado = SOLICITADO;

    @Column(name = "origen_colonia", nullable = false, length = 100)
    public String origenColonia;

    @Column(name = "origen_referencia", length = 160)
    public String origenReferencia;

    @Column(name = "origen_lat", precision = 9, scale = 6)
    public BigDecimal origenLat;

    @Column(name = "origen_lng", precision = 9, scale = 6)
    public BigDecimal origenLng;

    @Column(name = "destino_colonia", nullable = false, length = 100)
    public String destinoColonia;

    @Column(name = "destino_referencia", length = 160)
    public String destinoReferencia;

    @Column(name = "destino_lat", precision = 9, scale = 6)
    public BigDecimal destinoLat;

    @Column(name = "destino_lng", precision = 9, scale = 6)
    public BigDecimal destinoLng;

    @Column(nullable = false)
    public int pasajeros = 1;

    @Column(length = 300)
    public String notas;

    @Column(precision = 10, scale = 2)
    public BigDecimal estimado;

    /** Recargo nocturno de este viaje; ya va incluido en {@link #estimado}. */
    @Column(nullable = false, precision = 10, scale = 2)
    public BigDecimal recargo = BigDecimal.ZERO;

    @Column(precision = 10, scale = 2)
    public BigDecimal cobrado;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "chofer_id")
    public Usuario chofer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unidad_id")
    public TaxiUnidad unidad;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asignado_por")
    public Usuario asignadoPor;

    @Column(nullable = false)
    public Instant creado = Instant.now();

    public Instant asignado;
    public Instant llego;

    @Column(name = "a_bordo")
    public Instant aBordo;

    public Instant terminado;
    public Instant cancelado;

    /** PASAJERO, CHOFER o BASE. */
    @Column(name = "cancelado_por", length = 10)
    public String canceladoPor;

    @Column(name = "motivo_cancelacion", length = 200)
    public String motivoCancelacion;

    /** Hora a la que el pasajero quiere el taxi (null = ahora). */
    @Column(name = "programado_para")
    public Instant programadoPara;

    /** Ya se le recordó al pasajero (1 h antes). */
    @Column(nullable = false)
    public boolean recordatorio;

    /** El pasajero canceló un programado a menos de 15 min de la hora. */
    @Column(name = "cancelacion_tardia", nullable = false)
    public boolean cancelacionTardia;

    /** Rol de turnos: a quién se le ofrece ahora y hasta cuándo puede contestar. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "oferta_chofer_id")
    public Usuario ofertaChofer;

    @Column(name = "oferta_vence")
    public Instant ofertaVence;

    /** Ya se le ofreció a toda la fila y nadie lo tomó: lo puede tomar cualquiera. */
    @Column(name = "rol_abierto", nullable = false)
    public boolean rolAbierto;

    /** Se pidió sin cuenta (ver {@link Invitados}). Sigue en true aunque después lo sume a su cuenta. */
    @Column(nullable = false)
    public boolean invitado;

    /** Huella de la clave con que el invitado ve su viaje; null si ya no la necesita. */
    @Column(name = "invitado_hash", length = 64)
    public String invitadoHash;

    void quitarOferta() {
        ofertaChofer = null;
        ofertaVence = null;
    }

    boolean ofrecidoA(Usuario chofer) {
        return SOLICITADO.equals(estado) && ofertaChofer != null && ofertaChofer.id.equals(chofer.id);
    }

    /** Vivo: programado o en curso (se pueden mandar mensajes y cancelar). */
    public boolean activo() {
        return PROGRAMADO.equals(estado) || ACTIVOS.contains(estado);
    }

    /** El viaje que el chofer trae en curso, si tiene. */
    public static java.util.Optional<Viaje> enCursoDe(Usuario chofer) {
        return find("chofer = ?1 and estado in ?2", chofer, CON_CHOFER).firstResultOptional();
    }
}
