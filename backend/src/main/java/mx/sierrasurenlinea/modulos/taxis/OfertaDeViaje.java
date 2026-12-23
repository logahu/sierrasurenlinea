package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Set;
import java.util.stream.Collectors;

/** Un chofer que ya dejó pasar un viaje: lo rechazó, no contestó o lo soltó. No se le vuelve a ofrecer. */
@Entity
@Table(name = "taxi_oferta")
public class OfertaDeViaje extends PanacheEntityBase {

    static final String RECHAZO = "RECHAZO";
    static final String SIN_RESPUESTA = "SIN_RESPUESTA";
    static final String SOLTO = "SOLTO";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "viaje_id", nullable = false)
    public Long viajeId;

    @Column(name = "chofer_id", nullable = false)
    public Long choferId;

    @Column(nullable = false, length = 14)
    public String resultado;

    @Column(nullable = false)
    public Instant creado;

    static void anotar(Long viajeId, Long choferId, String resultado) {
        OfertaDeViaje o = new OfertaDeViaje();
        o.viajeId = viajeId;
        o.choferId = choferId;
        o.resultado = resultado;
        o.creado = Instant.now();
        o.persist();
    }

    static Set<Long> yaLoDejaronPasar(Long viajeId) {
        return OfertaDeViaje.<OfertaDeViaje>list("viajeId", viajeId).stream().map(o -> o.choferId).collect(Collectors.toSet());
    }
}
