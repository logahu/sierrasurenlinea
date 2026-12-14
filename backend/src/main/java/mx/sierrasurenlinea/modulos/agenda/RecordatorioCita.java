package mx.sierrasurenlinea.modulos.agenda;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

/**
 * El recordatorio de una cita (tabla {@code agenda_recordatorio}): el token de su página pública
 * ({@code /cita/<token>}), cuándo y por dónde se envió y qué contestó el cliente.
 */
@Entity
@Table(name = "agenda_recordatorio")
public class RecordatorioCita extends PanacheEntityBase {

    public static final String WHATSAPP = "WHATSAPP";
    public static final String CONFIRMADA = "CONFIRMADA";
    public static final String CAMBIO = "CAMBIO";
    public static final String CANCELADA = "CANCELADA";
    public static final String APARTAR = "APARTAR";
    public static final String NO = "NO";

    private static final SecureRandom AZAR = new SecureRandom();

    @Id
    @Column(name = "pedido_id")
    public Long pedidoId;

    @Column(nullable = false, length = 43, unique = true)
    public String token;

    /** Cuándo se envió el recordatorio; null = aún no. */
    public Instant enviado;

    /** Por dónde: WHATSAPP; null si no se pudo enviar. */
    @Column(length = 10)
    public String canal;

    /** CONFIRMADA, CAMBIO (eligió otro horario) o CANCELADA; null si no ha contestado. */
    @Column(length = 12)
    public String respuesta;

    public Instant respondido;

    /** Cuándo se mandó el aviso de retoque de esta cita (ya realizada); null = aún no. */
    @Column(name = "retoque_enviado")
    public Instant retoqueEnviado;

    /** Lo que contestó al aviso de retoque: APARTAR o NO; null si nada. */
    @Column(name = "retoque_respuesta", length = 12)
    public String retoqueRespuesta;

    /** El de la cita; si no existe lo crea (con su token) sin enviar nada. */
    public static RecordatorioCita de(Long pedidoId) {
        RecordatorioCita r = findById(pedidoId);
        if (r == null) {
            r = new RecordatorioCita();
            r.pedidoId = pedidoId;
            r.token = nuevoToken();
            r.persist();
        }
        return r;
    }

    public static Optional<RecordatorioCita> porToken(String token) {
        return token == null || token.isBlank() ? Optional.empty() : find("token", token).firstResultOptional();
    }

    void contesto(String respuesta, Instant cuando) {
        this.respuesta = respuesta;
        this.respondido = cuando;
    }

    /** 32 bytes al azar en base64url: 43 caracteres, imposible de adivinar. */
    static String nuevoToken() {
        byte[] b = new byte[32];
        AZAR.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }
}
