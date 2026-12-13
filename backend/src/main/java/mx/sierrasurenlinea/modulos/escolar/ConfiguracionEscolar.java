package mx.sierrasurenlinea.modulos.escolar;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.CicloDto;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.EdicionCiclo;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.EdicionGrupo;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.EdicionNivel;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.GrupoDto;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.NivelDto;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.NuevoGrupo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Configuración de una escuela: los niveles que imparte (con RVOE y CCT), sus ciclos escolares y
 * los grupos de cada ciclo. Todo cambio queda en la bitácora. Corre en la transacción de quien llama.
 */
@ApplicationScoped
public class ConfiguracionEscolar {

    /** Entidad de la bitácora para todo lo de control escolar. */
    public static final String ENTIDAD = "ESCOLAR";

    /** Falla con 404 si el negocio no tiene prendido el control escolar. */
    public static Negocio exigirModulo(Negocio n) {
        if (!n.tieneModulo(Modulo.ESCOLAR)) {
            throw Errores.de(Status.NOT_FOUND, n.nombre + " no tiene control escolar.");
        }
        return n;
    }

    // ---------------------------------------------------------------- Niveles

    /** Los cinco niveles, con lo que la escuela haya guardado de cada uno. */
    public List<NivelDto> niveles(Negocio n) {
        return Arrays.stream(Nivel.values()).map(nv -> NivelEscolar.de(n, nv)
                        .map(g -> new NivelDto(nv.name(), nv.nombre, nv.grados, true, g.activo, g.rvoe, g.cct))
                        .orElse(new NivelDto(nv.name(), nv.nombre, nv.grados, false, false, null, null)))
                .toList();
    }

    public NivelDto guardarNivel(Negocio n, String clave, EdicionNivel e, Usuario quien) {
        Nivel nivel = Nivel.de(clave);
        NivelEscolar g = NivelEscolar.de(n, nivel).orElseGet(() -> {
            NivelEscolar x = new NivelEscolar();
            x.negocio = n;
            x.nivel = nivel;
            return x;
        });
        g.activo = e.activo();
        g.rvoe = clave(e.rvoe());
        g.cct = clave(e.cct());
        g.actualizado = Instant.now();
        g.persist();
        Bitacora.anotar(quien, n, ENTIDAD, g.id, (g.activo ? "Configuró " : "Desactivó ") + nivel.nombre,
                "RVOE " + (g.rvoe == null ? "sin capturar" : g.rvoe) + " · CCT " + (g.cct == null ? "sin capturar" : g.cct));
        return new NivelDto(nivel.name(), nivel.nombre, nivel.grados, true, g.activo, g.rvoe, g.cct);
    }

    // ---------------------------------------------------------------- Ciclos

    public List<CicloDto> ciclos(Negocio n) {
        return CicloEscolar.<CicloEscolar>list("negocio = ?1 order by inicio desc", n).stream().map(CicloDto::de).toList();
    }

    public CicloDto crearCiclo(Negocio n, EdicionCiclo e, Usuario quien) {
        validarFechas(e);
        String nombre = e.nombre().trim();
        if (CicloEscolar.count("negocio = ?1 and nombre = ?2", n, nombre) > 0) {
            throw Errores.de(Status.CONFLICT, "Ya existe el ciclo " + nombre + ".");
        }
        CicloEscolar c = new CicloEscolar();
        c.negocio = n;
        c.nombre = nombre;
        c.inicio = e.inicio();
        c.fin = e.fin();
        c.persist();
        // El primer ciclo de la escuela es el actual aunque no se pida.
        if (e.actual() || CicloEscolar.count("negocio = ?1", n) == 1) {
            hacerActual(n, c);
        }
        Bitacora.anotar(quien, n, ENTIDAD, c.id, "Creó el ciclo " + c.nombre,
                c.inicio + " a " + c.fin + (c.actual ? " · actual" : ""));
        return CicloDto.de(c);
    }

    public CicloDto editarCiclo(Negocio n, Long id, EdicionCiclo e, Usuario quien) {
        validarFechas(e);
        CicloEscolar c = ciclo(n, id);
        String nombre = e.nombre().trim();
        if (CicloEscolar.count("negocio = ?1 and nombre = ?2 and id <> ?3", n, nombre, id) > 0) {
            throw Errores.de(Status.CONFLICT, "Ya existe el ciclo " + nombre + ".");
        }
        c.nombre = nombre;
        c.inicio = e.inicio();
        c.fin = e.fin();
        if (e.actual()) {
            hacerActual(n, c);
        }
        Bitacora.anotar(quien, n, ENTIDAD, c.id, "Editó el ciclo " + c.nombre,
                c.inicio + " a " + c.fin + (c.actual ? " · actual" : ""));
        return CicloDto.de(c);
    }

    private static void hacerActual(Negocio n, CicloEscolar c) {
        CicloEscolar.update("actual = false where negocio = ?1 and id <> ?2", n, c.id);
        c.actual = true;
    }

    static void validarFechas(EdicionCiclo e) {
        if (!e.fin().isAfter(e.inicio())) {
            throw Errores.de(Status.BAD_REQUEST, "El ciclo debe terminar después de empezar.");
        }
    }

    static CicloEscolar ciclo(Negocio n, Long id) {
        CicloEscolar c = CicloEscolar.findById(id);
        if (c == null || !c.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese ciclo.");
        }
        return c;
    }

    // ---------------------------------------------------------------- Grupos

    /** Grupos de un ciclo; sin ciclo, los del ciclo actual. */
    public List<GrupoDto> grupos(Negocio n, Long cicloId) {
        CicloEscolar c = cicloId == null ? CicloEscolar.actualDe(n).orElse(null) : ciclo(n, cicloId);
        if (c == null) {
            return List.of();
        }
        return Grupo.<Grupo>list("ciclo = ?1 order by nivel, grado, nombre", c).stream().map(GrupoDto::de).toList();
    }

    public GrupoDto crearGrupo(Negocio n, NuevoGrupo e, Usuario quien) {
        CicloEscolar c = ciclo(n, e.cicloId());
        Nivel nivel = Nivel.de(e.nivel());
        if (!NivelEscolar.de(n, nivel).map(g -> g.activo).orElse(false)) {
            throw Errores.de(Status.CONFLICT, "Primero activa " + nivel.nombre + " en los niveles de la escuela.");
        }
        nivel.validarGrado(e.grado());
        String nombre = nombreGrupo(e.nombre());
        if (Grupo.count("ciclo = ?1 and nivel = ?2 and grado = ?3 and nombre = ?4", c, nivel, e.grado(), nombre) > 0) {
            throw Errores.de(Status.CONFLICT, "Ya existe ese grupo en el ciclo " + c.nombre + ".");
        }
        Grupo g = new Grupo();
        g.negocio = n;
        g.ciclo = c;
        g.nivel = nivel;
        g.grado = e.grado();
        g.nombre = nombre;
        g.cupo = e.cupo();
        g.persist();
        Bitacora.anotar(quien, n, ENTIDAD, g.id, "Creó el grupo " + g.etiqueta(),
                "Ciclo " + c.nombre + (g.cupo == null ? "" : " · cupo " + g.cupo));
        return GrupoDto.de(g);
    }

    public GrupoDto editarGrupo(Negocio n, Long id, EdicionGrupo e, Usuario quien) {
        Grupo g = grupo(n, id);
        String nombre = nombreGrupo(e.nombre());
        if (Grupo.count("ciclo = ?1 and nivel = ?2 and grado = ?3 and nombre = ?4 and id <> ?5",
                g.ciclo, g.nivel, g.grado, nombre, g.id) > 0) {
            throw Errores.de(Status.CONFLICT, "Ya existe ese grupo en el ciclo " + g.ciclo.nombre + ".");
        }
        if (e.cupo() != null && e.cupo() < Inscripcion.inscritosEn(g)) {
            throw Errores.de(Status.CONFLICT, "El grupo ya tiene más alumnos inscritos que ese cupo.");
        }
        g.nombre = nombre;
        g.cupo = e.cupo();
        g.activo = e.activo();
        Bitacora.anotar(quien, n, ENTIDAD, g.id, "Editó el grupo " + g.etiqueta(),
                (g.cupo == null ? "Sin cupo" : "Cupo " + g.cupo) + (g.activo ? "" : " · desactivado"));
        return GrupoDto.de(g);
    }

    static Grupo grupo(Negocio n, Long id) {
        Grupo g = Grupo.findById(id);
        if (g == null || !g.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese grupo.");
        }
        return g;
    }

    /** "a " → "A". */
    static String nombreGrupo(String nombre) {
        return nombre.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    /** Una clave oficial (RVOE, CCT) sin espacios a los lados y en mayúsculas; vacía = null. */
    static String clave(String s) {
        return s == null || s.isBlank() ? null : s.trim().toUpperCase(Locale.ROOT);
    }
}
