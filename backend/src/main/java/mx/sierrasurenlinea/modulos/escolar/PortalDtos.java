package mx.sierrasurenlinea.modulos.escolar;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.Boleta;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.EstadoDeCuenta;

import java.time.Instant;
import java.util.List;

/** Lo que viaja en el portal de padres y en las circulares. */
public final class PortalDtos {

    private PortalDtos() {
    }

    // ---------------------------------------------------------------- Del lado de la escuela

    /** El código se muestra solo esta vez; la escuela lo manda por WhatsApp con el mensaje y el enlace. */
    public record InvitacionPortal(Long tutorId, String tutor, String telefono, String codigo, Instant vence,
                                   String enlace, String mensaje) {
    }

    public record NuevaCircular(
            @NotBlank(message = "Escribe el título.") @Size(max = 120, message = "El título es muy largo (máx. 120).") String titulo,
            @NotBlank(message = "Escribe el aviso.") @Size(max = 4000, message = "El aviso es muy largo (máx. 4000).") String cuerpo,
            @NotBlank(message = "Elige a quién va dirigida.") String alcance,
            String nivel, Long grupoId, Long alumnoId) {
    }

    /** familias: tutores a quienes va; conAcceso: de ellos, los que entran al portal; leidas: los que ya la leyeron. */
    public record CircularDto(Long id, String titulo, String cuerpo, String alcance, String nivel, Long grupoId,
                              Long alumnoId, String destino, String autor, Instant publicada, Instant retirada,
                              long familias, long conAcceso, long leidas) {
    }

    public record LecturaDto(Long tutorId, String tutor, String telefono, String alumnos, boolean conAcceso,
                             Instant leida) {
    }

    public record DetalleCircular(CircularDto circular, List<LecturaDto> lecturas) {
    }

    // ---------------------------------------------------------------- Del lado de los padres

    public record Vinculacion(
            @NotBlank(message = "Escribe el código que te dio la escuela.") @Size(max = 20, message = "El código no es válido.") String codigo) {
    }

    public record HijoDto(Long alumnoId, String nombre, String escuela, String escuelaSlug, String grupo,
                          String parentesco, long avisosSinLeer) {
    }

    public record AvisoParaPadres(Long id, String escuela, String titulo, String cuerpo, String destino,
                                  Instant publicada, Instant leida, List<String> alumnos) {
    }

    public record MiEscuela(List<HijoDto> hijos, List<AvisoParaPadres> avisos) {
    }

    /** boleta y cuenta pueden faltar: sin inscripción en el ciclo actual, o si la escuela no cobra por aquí. */
    public record PortalHijo(HijoDto hijo, Boleta boleta, EstadoDeCuenta cuenta, List<AvisoParaPadres> avisos,
                             /** ¿La escuela recibe pagos en línea? */ boolean pagoEnLinea) {
    }

    /** Qué cargos paga (vacío = todos los pendientes). */
    public record PagarEnLinea(@Size(max = 40, message = "Son demasiados cargos.") List<Long> cargos) {
    }

    /** Al sitio: /pago/{token}. */
    public record IrAPagar(String token) {
    }
}
