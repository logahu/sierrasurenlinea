package mx.sierrasurenlinea.modulos.escolar;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Lo que entra y sale por la API académica: materias, periodos, calificaciones, asistencia y boleta. */
public final class AcademicoDtos {

    private AcademicoDtos() {
    }

    public record MateriaDto(Long id, String nivel, int grado, String nombre, int orden, boolean activa) {
        static MateriaDto de(Materia m) {
            return new MateriaDto(m.id, m.nivel.name(), m.grado, m.nombre, m.orden, m.activa);
        }
    }

    public record EdicionMateria(
            @NotBlank(message = "Falta el nivel.") String nivel,
            int grado,
            @NotBlank(message = "Escribe el nombre de la materia.") @Size(max = 60) String nombre,
            @Min(0) @Max(99) int orden,
            boolean activa) {
    }

    public record PeriodoDto(Long id, Long cicloId, String nombre, int orden, LocalDate inicio, LocalDate fin, boolean cerrado) {
        static PeriodoDto de(PeriodoEscolar p) {
            return new PeriodoDto(p.id, p.ciclo.id, p.nombre, p.orden, p.inicio, p.fin, p.cerrado);
        }
    }

    public record EdicionPeriodo(
            @NotBlank(message = "Escribe el nombre del periodo, por ejemplo 1er trimestre.") @Size(max = 40) String nombre,
            @Min(1) @Max(12) int orden,
            @NotNull(message = "Falta la fecha de inicio.") LocalDate inicio,
            @NotNull(message = "Falta la fecha de fin.") LocalDate fin,
            boolean cerrado) {
    }

    // ---------------------------------------------------------------- Calificaciones

    public record RenglonCalificacion(Long alumnoId, String alumno, BigDecimal valor, String observacion) {
    }

    /** numerica = false en preescolar: solo observaciones. */
    public record CapturaCalificaciones(Long grupoId, String grupo, Long materiaId, String materia, Long periodoId,
                                        String periodo, boolean cerrado, boolean numerica,
                                        List<RenglonCalificacion> alumnos) {
    }

    public record CalificacionCapturada(@NotNull Long alumnoId, BigDecimal valor, @Size(max = 300) String observacion) {
    }

    public record GuardarCalificaciones(
            @NotNull(message = "Falta la materia.") Long materiaId,
            @NotNull(message = "Falta el periodo.") Long periodoId,
            @NotNull @Valid List<CalificacionCapturada> calificaciones) {
    }

    // ---------------------------------------------------------------- Asistencia

    /** estado null = no se ha pasado lista. */
    public record RenglonAsistencia(Long alumnoId, String alumno, String estado, String nota) {
    }

    public record PaseDeLista(Long grupoId, String grupo, LocalDate fecha, List<RenglonAsistencia> alumnos) {
    }

    public record RegistroAsistencia(@NotNull Long alumnoId, String estado, @Size(max = 120) String nota) {
    }

    public record GuardarAsistencia(
            @NotNull(message = "Falta la fecha.") LocalDate fecha,
            @NotNull @Valid List<RegistroAsistencia> registros) {
    }

    public record Falta(Long alumnoId, String alumno, String grupo, String estado, String nota, String tutor, String telefono) {
    }

    // ---------------------------------------------------------------- Boleta

    public record RenglonBoleta(String materia, List<BigDecimal> calificaciones, BigDecimal promedio,
                                List<String> observaciones) {
    }

    public record ResumenAsistencia(long asistencias, long faltas, long retardos, long justificadas) {
    }

    public record Boleta(String escuela, String nivel, String rvoe, String cct, String ciclo, Long alumnoId, String alumno,
                         String curp, String grupo, boolean numerica, List<String> periodos, List<RenglonBoleta> materias,
                         BigDecimal promedioGeneral, ResumenAsistencia asistencia) {
    }
}
