package mx.sierrasurenlinea.modulos.escolar;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.MateriaDto;
import mx.sierrasurenlinea.modulos.escolar.PersonalDtos.AsignacionDto;
import mx.sierrasurenlinea.modulos.escolar.PersonalDtos.EdicionPersona;
import mx.sierrasurenlinea.modulos.escolar.PersonalDtos.GrupoACargo;
import mx.sierrasurenlinea.modulos.escolar.PersonalDtos.NuevaAsignacion;
import mx.sierrasurenlinea.modulos.escolar.PersonalDtos.NuevaPersona;
import mx.sierrasurenlinea.modulos.escolar.PersonalDtos.Persona;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.AltaDeUsuarios;
import mx.sierrasurenlinea.plataforma.seguridad.Contrasenas;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Personal de una escuela: maestros y caja, que da de alta su encargado (o el administrador), y los
 * grupos y materias a cargo de cada maestro. Corre en la transacción de quien llama.
 */
@ApplicationScoped
public class PersonalEscolar {

    private static final List<String> ROLES = List.of(Rol.MAESTRO, Rol.CAJA);

    public List<Persona> listar(Negocio n) {
        return Usuario.<Usuario>list("negocio = ?1 and rol in ?2 order by activo desc, rol desc, nombre", n, ROLES).stream()
                .map(PersonalEscolar::persona).toList();
    }

    public Persona crear(Negocio n, NuevaPersona e, Usuario quien) {
        String rol = e.rol().trim().toUpperCase(Locale.ROOT);
        if (!ROLES.contains(rol)) {
            throw Errores.de(Status.BAD_REQUEST, "El personal de la escuela es MAESTRO o CAJA.");
        }
        String telefono = AltaDeUsuarios.telefonoLibre(e.telefono(), null);
        Contrasenas.validarNueva(e.contrasena());
        Usuario u = new Usuario();
        u.nombre = e.nombre().trim();
        u.telefono = telefono;
        u.rol = rol;
        u.negocio = n;
        u.contrasenaHash = Contrasenas.cifrar(e.contrasena());
        u.persist();
        Bitacora.anotar(quien, n, Bitacora.USUARIO, u.id, "Dio de alta a " + u.nombre + " como " + nombreRol(rol) + " de " + n.nombre,
                "Teléfono " + u.telefono);
        return persona(u);
    }

    public Persona editar(Negocio n, Long id, EdicionPersona e, Usuario quien) {
        Usuario u = persona(n, id);
        u.nombre = e.nombre().trim();
        if (e.telefono() != null && !e.telefono().isBlank()) {
            u.telefono = AltaDeUsuarios.telefonoLibre(e.telefono(), u);
        }
        if (e.activo() != u.activo) {
            Bitacora.anotar(quien, n, Bitacora.USUARIO, u.id, (e.activo() ? "Devolvió el acceso a " : "Quitó el acceso a ") + u.nombre,
                    nombreRol(u.rol) + " de " + n.nombre);
            u.activo = e.activo();
        }
        return persona(u);
    }

    public void cambiarContrasena(Negocio n, Long id, String nueva, Usuario quien) {
        Usuario u = persona(n, id);
        Contrasenas.validarNueva(nueva);
        u.contrasenaHash = Contrasenas.cifrar(nueva);
        u.intentosFallidos = 0;
        u.bloqueadoHasta = null;
        Bitacora.anotar(quien, n, Bitacora.USUARIO, u.id, "Puso una contraseña nueva a " + u.nombre, null);
    }

    public Persona asignar(Negocio n, Long id, NuevaAsignacion e, Usuario quien) {
        Usuario u = persona(n, id);
        if (!Rol.MAESTRO.equals(u.rol)) {
            throw Errores.de(Status.BAD_REQUEST, "Solo los maestros tienen grupos a su cargo.");
        }
        Grupo g = ConfiguracionEscolar.grupo(n, e.grupoId());
        Materia m = null;
        if (e.materiaId() != null) {
            m = Academico.materia(n, e.materiaId());
            if (m.nivel != g.nivel || m.grado != g.grado) {
                throw Errores.de(Status.BAD_REQUEST, m.nombre + " no es de " + g.nivel.nombre + " " + g.grado + ".º.");
            }
        }
        long ya = m == null ? Asignacion.count("maestro = ?1 and grupo = ?2 and materia is null", u, g)
                : Asignacion.count("maestro = ?1 and grupo = ?2 and materia = ?3", u, g, m);
        if (ya > 0) {
            throw Errores.de(Status.CONFLICT, u.nombre + " ya tiene eso a su cargo.");
        }
        Asignacion a = new Asignacion();
        a.negocio = n;
        a.maestro = u;
        a.grupo = g;
        a.materia = m;
        a.persist();
        Bitacora.anotar(quien, n, Bitacora.USUARIO, u.id, "Asignó a " + u.nombre + " " + g.etiqueta(),
                m == null ? "Todas las materias (titular)" : m.nombre);
        return persona(u);
    }

    public Persona quitarAsignacion(Negocio n, Long id, Long asignacionId, Usuario quien) {
        Usuario u = persona(n, id);
        Asignacion a = Asignacion.findById(asignacionId);
        if (a == null || !a.maestro.id.equals(u.id)) {
            throw Errores.de(Status.NOT_FOUND, "Esa asignación no es de " + u.nombre + ".");
        }
        String que = a.grupo.etiqueta() + (a.materia == null ? "" : " · " + a.materia.nombre);
        a.delete();
        Bitacora.anotar(quien, n, Bitacora.USUARIO, u.id, "Quitó a " + u.nombre + " " + que, null);
        return persona(u);
    }

    /**
     * Los grupos del ciclo actual que puede atender quien entra, con las materias que puede calificar:
     * el maestro, solo lo asignado; el administrador y el encargado, todos.
     */
    public List<GrupoACargo> gruposACargo(Negocio n, Usuario u) {
        CicloEscolar actual = CicloEscolar.actualDe(n).orElse(null);
        if (actual == null) {
            return List.of();
        }
        if (!Rol.MAESTRO.equals(u.rol)) {
            return Grupo.<Grupo>list("ciclo = ?1 and activo = true order by nivel, grado, nombre", actual).stream()
                    .map(g -> new GrupoACargo(g.id, g.etiqueta(), g.nivel.name(), g.grado, true,
                            Materia.delGrupo(g).stream().map(MateriaDto::de).toList()))
                    .toList();
        }
        Map<Grupo, List<Asignacion>> porGrupo = new LinkedHashMap<>();
        Asignacion.<Asignacion>list("maestro = ?1 and grupo.ciclo = ?2 and grupo.activo = true"
                        + " order by grupo.nivel, grupo.grado, grupo.nombre", u, actual)
                .forEach(a -> porGrupo.computeIfAbsent(a.grupo, x -> new ArrayList<>()).add(a));
        List<GrupoACargo> grupos = new ArrayList<>();
        porGrupo.forEach((g, asignaciones) -> {
            boolean todas = asignaciones.stream().anyMatch(a -> a.materia == null);
            List<MateriaDto> materias = (todas ? Materia.delGrupo(g)
                    : asignaciones.stream().map(a -> a.materia).filter(m -> m.activa).toList())
                    .stream().map(MateriaDto::de).toList();
            grupos.add(new GrupoACargo(g.id, g.etiqueta(), g.nivel.name(), g.grado, todas, materias));
        });
        return grupos;
    }

    private static Usuario persona(Negocio n, Long id) {
        Usuario u = Usuario.findById(id);
        if (u == null || !ROLES.contains(u.rol) || u.negocio == null || !u.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "Esa persona no es del personal de " + n.nombre + ".");
        }
        return u;
    }

    private static Persona persona(Usuario u) {
        List<AsignacionDto> asignaciones = Asignacion.<Asignacion>list(
                        "maestro = ?1 order by grupo.ciclo.inicio desc, grupo.nivel, grupo.grado, grupo.nombre", u)
                .stream().map(AsignacionDto::de).toList();
        return new Persona(u.id, u.nombre, u.telefono, u.rol, u.activo, asignaciones);
    }

    static String nombreRol(String rol) {
        return Rol.MAESTRO.equals(rol) ? "maestro" : "caja";
    }
}
