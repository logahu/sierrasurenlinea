package mx.sierrasurenlinea.modulos.agenda;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;

/**
 * Configuración de la agenda de un negocio (tabla {@code agenda_config}): cuánto dura cada bloque
 * de cita y el horario semanal. Si está prendida o apagada lo dice el módulo en {@code negocio_modulo}.
 */
@Entity
@Table(name = "agenda_config")
public class AgendaConfig extends PanacheEntityBase {

    /** Duración de un bloque si el negocio nunca configuró su agenda. */
    public static final int MINUTOS = 60;

    @Id
    @Column(name = "negocio_id")
    public Long negocioId;

    /** Minutos de cada bloque (los servicios ocupan 1 o más). */
    @Column(name = "minutos_cita", nullable = false)
    public int minutosCita = MINUTOS;

    /** {"1":["10:00","19:00"], ... "7":null}; 1 = lunes. Lo interpreta {@link HorarioCitas}. */
    @Column(name = "horario_citas", length = 500)
    public String horarioCitas;

    /** Manda el recordatorio por WhatsApp un día antes de cada cita (Meta cobra cada plantilla). */
    @Column(name = "recordatorios", nullable = false)
    public boolean recordatorios;

    /** La configuración guardada o, si nunca se configuró, la de omisión (sin guardar). */
    public static AgendaConfig de(Negocio n) {
        AgendaConfig c = findById(n.id);
        if (c == null) {
            c = new AgendaConfig();
            c.negocioId = n.id;
        }
        return c;
    }

    public HorarioCitas horario() {
        return HorarioCitas.de(horarioCitas);
    }
}
