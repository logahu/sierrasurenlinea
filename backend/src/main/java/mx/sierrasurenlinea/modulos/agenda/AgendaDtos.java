package mx.sierrasurenlinea.modulos.agenda;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Lo que entra y sale de la agenda en el panel (antes dentro de AdminAgendaResource). Los nombres
 * de los campos son el JSON que usa el frontend: no cambiarlos.
 */
public final class AgendaDtos {

    private AgendaDtos() {
    }

    public record Profesional(Long id, String nombre, String especialidades, String rol, String avatar) {
    }

    public record CitaDto(Long pedidoId, String folio, String estado, LocalDateTime inicio, LocalDateTime fin,
                          Long empleadoId, String empleadoNombre, String clienteNombre, String clienteTelefono,
                          List<String> servicios, String notas, boolean prueba,
                          /** Categoría del primer servicio (para el color en la agenda); null si no se sabe. */
                          String categoria,
                          /** Cae en un horario sin servicio: hay que avisar al cliente y reprogramarla. */
                          boolean sinServicio,
                          /** Lo que contestó el cliente al recordatorio: CONFIRMADA o CAMBIO; null si nada. */
                          String respuestaCliente) {
    }

    /** Rango sin servicio; {@code empleadoId} null = todo el negocio. */
    public record BloqueoDto(Long id, LocalDateTime inicio, LocalDateTime fin, Long empleadoId, String empleadoNombre,
                             String motivo, int citasAfectadas) {
    }

    public record NuevoBloqueo(
            /** Primer día (2026-12-24). */
            @NotBlank(message = "Elige el día.") String fecha,
            /** Último día, para bloquear días completos; null = solo {@code fecha}. */
            String fechaFin,
            /** De qué hora a qué hora (solo en {@code fecha}); null = todo el día. */
            String horaInicio, String horaFin,
            /** null = todo el negocio. */
            Long empleadoId,
            @Size(max = 80, message = "El motivo es de máximo 80 letras.") String motivo,
            /** Guardar aunque haya citas en ese horario (se avisa y se reprograman). */
            boolean confirmar) {
    }

    /** Si hay citas y no se confirmó, {@code bloqueo} viene vacío y {@code afectadas} dice cuáles. */
    public record ResultadoBloqueo(BloqueoDto bloqueo, List<CitaDto> afectadas) {
    }

    public record AgendaDto(String negocioSlug, String negocioNombre, boolean soloMias, List<Profesional> profesionales,
                            List<CitaDto> citas,
                            /** Categorías del negocio en su orden (fijan el color de cada una en la agenda). */
                            List<String> categorias,
                            /** Horario de citas: 1 = lunes … 7 = domingo; sin llave = cerrado. */
                            Map<Integer, List<String>> horario,
                            int minutosCita,
                            /** Horarios sin servicio en el rango (los del empleado: suyos y del negocio). */
                            List<BloqueoDto> bloqueos) {
    }

    public record Configuracion(boolean activa, int minutosCita, Map<Integer, List<String>> horario,
                                /** Recordatorio por WhatsApp un día antes de cada cita. */
                                boolean recordatorios) {
    }

    public record EdicionConfiguracion(
            boolean activa,
            @Min(value = 15, message = "Cada cita dura al menos 15 minutos.") @Max(240) int minutosCita,
            /** 1 = lunes … 7 = domingo; null o vacío = cerrado. */
            @NotNull Map<Integer, List<String>> horario,
            /** Recordatorio por WhatsApp un día antes; null = no cambia. */
            Boolean recordatorios) {
    }

    /** Un servicio del negocio y cada cuántos días se invita a volver por él (null = sin aviso). */
    public record RetoqueDto(Long productoId, String servicio, String categoria, Integer dias) {
    }

    public record CambioRetoque(
            /** null quita el aviso. */
            @Min(value = RetoqueDeServicio.MIN_DIAS, message = "El aviso de retoque es de 7 a 365 días.")
            @Max(value = RetoqueDeServicio.MAX_DIAS, message = "El aviso de retoque es de 7 a 365 días.") Integer dias) {
    }

    public record CambioHorario(@NotBlank(message = "Elige el día.") String fecha,
                                @NotBlank(message = "Elige la hora.") String hora, Long empleadoId) {
    }
}
