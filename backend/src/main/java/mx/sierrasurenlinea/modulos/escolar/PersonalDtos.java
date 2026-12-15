package mx.sierrasurenlinea.modulos.escolar;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.MateriaDto;

import java.util.List;

/** Personal de la escuela (maestros y caja) y lo que tiene a su cargo cada maestro. */
public final class PersonalDtos {

    private PersonalDtos() {
    }

    /** materiaId null = todas las materias del grupo. */
    public record AsignacionDto(Long id, Long grupoId, String grupo, Long materiaId, String materia) {
        static AsignacionDto de(Asignacion a) {
            return new AsignacionDto(a.id, a.grupo.id, a.grupo.etiqueta(), a.materia == null ? null : a.materia.id,
                    a.materia == null ? "Todas las materias" : a.materia.nombre);
        }
    }

    public record Persona(Long id, String nombre, String telefono, String rol, boolean activo, List<AsignacionDto> asignaciones) {
    }

    public record NuevaPersona(
            @NotBlank(message = "Escribe el nombre.") @Size(max = 100) String nombre,
            @NotBlank(message = "Escribe el teléfono (10 dígitos); con él entra al panel.") String telefono,
            @NotBlank(message = "Elige si es maestro o caja.") String rol,
            @NotBlank(message = "Escribe una contraseña.") String contrasena) {
    }

    public record EdicionPersona(
            @NotBlank(message = "Escribe el nombre.") @Size(max = 100) String nombre,
            String telefono,
            boolean activo) {
    }

    public record NuevaContrasena(@NotBlank(message = "Escribe la contraseña nueva.") String nueva) {
    }

    public record NuevaAsignacion(@NotNull(message = "Elige el grupo.") Long grupoId, Long materiaId) {
    }

    /** Un grupo que puede atender quien entra, con las materias que puede calificar en él. */
    public record GrupoACargo(Long grupoId, String grupo, String nivel, int grado, boolean todas, List<MateriaDto> materias) {
    }
}
