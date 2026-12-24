package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import mx.sierrasurenlinea.plataforma.comun.Hora;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import org.jboss.logging.Logger;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Choferes que llevan mucho tiempo ocupados y quizá olvidaron marcarse libres. Primero se le pregunta al
 * chofer y luego se avisa a la base, una vez cada uno. Nunca se libera solo: podría traer pasaje.
 */
@ApplicationScoped
public class OcupadosOlvidados {

    static final Duration PREGUNTAR = Duration.ofMinutes(20);
    static final Duration AVISAR_A_LA_BASE = Duration.ofMinutes(45);

    private static final Logger LOG = Logger.getLogger(OcupadosOlvidados.class);

    @Inject
    Event<Viajes.Aviso> avisos;

    @Scheduled(every = "60s", identity = "taxis-ocupados", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void cadaMinuto() {
        try {
            revisar(Instant.now());
        } catch (RuntimeException e) {
            LOG.warn("Taxis: no se pudieron revisar los choferes ocupados", e);
        }
    }

    /** Manda los avisos que tocan a la hora {@code ahora}; devuelve a cuántos choferes ocupados se refieren. */
    @Transactional
    public int revisar(Instant ahora) {
        List<MovimientoAsistencia> ocupados = MovimientoAsistencia.<MovimientoAsistencia>find(
                "from MovimientoAsistencia m where m.tipo = ?1 and m.fecha = ?2 and ((m.avisos = 0 and m.hora <= ?3) or (m.avisos = 1 and m.hora <= ?4))"
                        + " and not exists (select 1 from MovimientoAsistencia s where s.chofer = m.chofer and s.fecha = m.fecha and s.id > m.id)",
                Asistencia.OCUPADO, Hora.hoy(), ahora.minus(PREGUNTAR), ahora.minus(AVISAR_A_LA_BASE))
                .withLock(LockModeType.PESSIMISTIC_WRITE).list();
        for (MovimientoAsistencia m : ocupados) {
            if (m.avisos == 0) {
                avisos.fire(new Viajes.Aviso(m.chofer.id, null, "¿Sigues ocupado?",
                        "Si ya bajó tu pasaje, márcate libre para recibir viajes.", "ocupado-" + m.id, "/admin/mi-turno"));
                m.avisos = 1;
            }
            if (!m.hora.isAfter(ahora.minus(AVISAR_A_LA_BASE))) {
                avisarALaBase(m, Duration.between(m.hora, ahora).toMinutes());
                m.avisos = 2;
            }
        }
        return ocupados.size();
    }

    private void avisarALaBase(MovimientoAsistencia m, long minutos) {
        String unidad = m.unidad == null ? "" : " (unidad " + m.unidad.numero + ")";
        for (Usuario base : Usuario.<Usuario>list("negocio = ?1 and rol = ?2 and activo = true", m.negocio, Rol.BASE)) {
            avisos.fire(new Viajes.Aviso(base.id, null, m.chofer.nombre + unidad + " sigue ocupado",
                    "Lleva " + minutos + " min. Si ya terminó, márcalo libre en el pase de lista.", "ocupado-" + m.id,
                    "/admin/negocios/" + m.negocio.slug + "/taxis"));
        }
    }
}
