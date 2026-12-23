package mx.sierrasurenlinea.modulos.escolar;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Lo que entra y sale por la API de control escolar del panel. */
public final class EscolarDtos {

    private EscolarDtos() {
    }

    // ---------------------------------------------------------------- Niveles

    /** Un nivel de la escuela; configurado = false si nunca se guardó. */
    public record NivelDto(String nivel, String nombre, int grados, boolean configurado, boolean activo,
                           String rvoe, String cct) {
    }

    public record EdicionNivel(
            boolean activo,
            @Size(max = 30, message = "El RVOE tiene a lo más 30 caracteres.") String rvoe,
            @Size(max = 10, message = "La CCT tiene a lo más 10 caracteres.") String cct) {
    }

    // ---------------------------------------------------------------- Ciclos y grupos

    public record CicloDto(Long id, String nombre, LocalDate inicio, LocalDate fin, boolean actual) {
        static CicloDto de(CicloEscolar c) {
            return new CicloDto(c.id, c.nombre, c.inicio, c.fin, c.actual);
        }
    }

    public record EdicionCiclo(
            @NotBlank(message = "Escribe el nombre del ciclo, por ejemplo 2026-2027.") @Size(max = 20) String nombre,
            @NotNull(message = "Falta la fecha de inicio.") LocalDate inicio,
            @NotNull(message = "Falta la fecha de fin.") LocalDate fin,
            boolean actual) {
    }

    public record GrupoDto(Long id, Long cicloId, String nivel, int grado, String nombre, String etiqueta,
                           Integer cupo, long inscritos, boolean activo) {
        static GrupoDto de(Grupo g) {
            return new GrupoDto(g.id, g.ciclo.id, g.nivel.name(), g.grado, g.nombre, g.etiqueta(), g.cupo,
                    Inscripcion.inscritosEn(g), g.activo);
        }
    }

    public record NuevoGrupo(
            @NotNull(message = "Falta el ciclo.") Long cicloId,
            @NotBlank(message = "Falta el nivel.") String nivel,
            int grado,
            @NotBlank(message = "Escribe el nombre del grupo, por ejemplo A.") @Size(max = 10) String nombre,
            @Positive(message = "El cupo debe ser mayor que cero.") Integer cupo) {
    }

    public record EdicionGrupo(
            @NotBlank(message = "Escribe el nombre del grupo, por ejemplo A.") @Size(max = 10) String nombre,
            @Positive(message = "El cupo debe ser mayor que cero.") Integer cupo,
            boolean activo) {
    }

    // ---------------------------------------------------------------- Alumnos y tutores

    /** tutor: el que paga (o el primero); portal: LIGADO si algún tutor ya entra, INVITADO si hay un código vigente, o null. */
    public record AlumnoResumen(Long id, String nombreCompleto, String curp, String estado, Long grupoId,
                                String grupo, String tutor, String portal, BigDecimal saldo, BigDecimal saldoVencido) {
    }

    /** Los números de la escuela para el resumen del panel. cobradoMes: recibos aplicados del mes en curso. */
    public record ResumenEscolarDto(long alumnos, long grupos, long alumnosConAdeudo, BigDecimal vencido,
                                    BigDecimal cobradoMes, long familias, long familiasConPortal) {
    }

    /** portal: LIGADO (ya entra al portal de padres), INVITADO (tiene un código vigente) o null. */
    public record TutorDto(Long id, String nombre, String telefono, String correo, String parentesco, boolean paga,
                           String portal) {
        static TutorDto de(AlumnoTutor at) {
            return new TutorDto(at.tutor.id, at.tutor.nombre, at.tutor.telefono, at.tutor.correo, at.parentesco, at.paga,
                    PortalDePadres.estadoDelAcceso(at.tutor));
        }
    }

    public record InscripcionDto(Long id, Long cicloId, String ciclo, Long grupoId, String grupo, String estado) {
        static InscripcionDto de(Inscripcion i) {
            return new InscripcionDto(i.id, i.ciclo.id, i.ciclo.nombre, i.grupo.id, i.grupo.etiqueta(), i.estado);
        }
    }

    public record AlumnoDetalle(Long id, String nombre, String apellidoPaterno, String apellidoMaterno, String curp,
                                LocalDate fechaNacimiento, String estado, List<TutorDto> tutores,
                                List<InscripcionDto> inscripciones) {
    }

    public record EdicionAlumno(
            @NotBlank(message = "Falta el nombre del alumno.") @Size(max = 60) String nombre,
            @NotBlank(message = "Falta el apellido paterno.") @Size(max = 40) String apellidoPaterno,
            @Size(max = 40) String apellidoMaterno,
            @NotBlank(message = "Falta la CURP.") String curp,
            /** Vacía: se toma de la CURP. */
            LocalDate fechaNacimiento) {
    }

    public record EdicionTutor(
            @NotBlank(message = "Falta el nombre del tutor.") @Size(max = 80) String nombre,
            @NotBlank(message = "Falta el teléfono del tutor.") String telefono,
            @Email(message = "El correo del tutor no es válido.") @Size(max = 120) String correo,
            @NotBlank(message = "Falta el parentesco.") String parentesco,
            boolean paga) {
    }

    public record NuevaInscripcion(@NotNull(message = "Falta el grupo.") Long grupoId) {
    }
}
