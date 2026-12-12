package mx.sierrasurenlinea.modulos.cobros;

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
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** Cómo cobra en línea un negocio: su cuenta de Mercado Pago (tokens cifrados), anticipo y meses sin intereses. */
@Entity
@Table(name = "negocio_cobro")
public class NegocioCobro extends PanacheEntityBase {

    /** Plazos que se pueden ofrecer. */
    public static final List<Integer> PLAZOS = List.of(3, 6, 9, 12);

    @Id
    @Column(name = "negocio_id")
    public Long negocioId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "negocio_id")
    public Negocio negocio;

    @Column(name = "mp_user_id", length = 30)
    public String mpUserId;

    @Column(name = "mp_cuenta", length = 120)
    public String mpCuenta;

    /** Cifrado. */
    @Column(name = "access_token", length = 1000)
    public String accessToken;

    /** Cifrado. */
    @Column(name = "refresh_token", length = 1000)
    public String refreshToken;

    @Column(name = "token_vence")
    public Instant tokenVence;

    public Instant conectado;

    @Column(name = "anticipo_activo", nullable = false)
    public boolean anticipoActivo;

    @Column(name = "anticipo_monto", precision = 10, scale = 2)
    public BigDecimal anticipoMonto;

    @Column(name = "anticipo_minutos", nullable = false)
    public int anticipoMinutos = 20;

    @Column(name = "msi_activo", nullable = false)
    public boolean msiActivo;

    @Column(name = "msi_minimo", precision = 10, scale = 2)
    public BigDecimal msiMinimo;

    /** "3,6": plazos aceptados. */
    @Column(name = "msi_plazos", nullable = false, length = 20)
    public String msiPlazos = "3,6";

    @Column(length = 600)
    public String politica;

    @Column(nullable = false)
    public Instant actualizado = Instant.now();

    public static NegocioCobro de(Negocio n) {
        NegocioCobro c = findById(n.id);
        return c;
    }

    public static NegocioCobro deOCrear(Negocio n) {
        NegocioCobro c = findById(n.id);
        if (c == null) {
            c = new NegocioCobro();
            c.negocio = n;
            c.persist();
        }
        return c;
    }

    public boolean conectado() {
        return accessToken != null;
    }

    /** ¿Las citas piden anticipo? */
    public boolean pideAnticipo() {
        return conectado() && anticipoActivo && anticipoMonto != null && anticipoMonto.signum() > 0;
    }

    public List<Integer> plazos() {
        if (msiPlazos == null || msiPlazos.isBlank()) {
            return List.of();
        }
        return Arrays.stream(msiPlazos.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                .map(Integer::valueOf).filter(PLAZOS::contains).distinct().sorted().toList();
    }

    /** Plazos de meses sin intereses que aplican a un monto (vacío = solo un pago). */
    public List<Integer> plazosPara(BigDecimal monto) {
        if (!msiActivo || monto == null || (msiMinimo != null && monto.compareTo(msiMinimo) < 0)) {
            return List.of();
        }
        return plazos();
    }

    public static String plazosTexto(List<Integer> plazos) {
        return String.join(",", plazos.stream().filter(Objects::nonNull).filter(PLAZOS::contains).distinct().sorted()
                .map(String::valueOf).toList());
    }
}
