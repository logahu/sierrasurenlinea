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

import java.time.Instant;

/** Un mensaje del viaje: del pasajero, del chofer o de la base. */
@Entity
@Table(name = "taxi_mensaje")
public class MensajeViaje extends PanacheEntityBase {

    public static final String PASAJERO = "PASAJERO";
    public static final String CHOFER = "CHOFER";
    public static final String BASE = "BASE";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_id")
    public Viaje viaje;

    @Column(nullable = false, length = 10)
    public String de;

    @Column(nullable = false, length = 300)
    public String texto;

    @Column(nullable = false)
    public Instant creado = Instant.now();
}
