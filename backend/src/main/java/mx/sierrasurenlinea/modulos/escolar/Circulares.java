package mx.sierrasurenlinea.modulos.escolar;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.escolar.PortalDtos.AvisoParaPadres;
import mx.sierrasurenlinea.modulos.escolar.PortalDtos.CircularDto;
import mx.sierrasurenlinea.modulos.escolar.PortalDtos.DetalleCircular;
import mx.sierrasurenlinea.modulos.escolar.PortalDtos.LecturaDto;
import mx.sierrasurenlinea.modulos.escolar.PortalDtos.NuevaCircular;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.comun.Hora;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Circulares: avisos de la escuela a toda la escuela, a un nivel, a un grupo o a un alumno. Los
 * padres con acceso al portal las leen ahí y queda el acuse; a los demás la escuela les escribe por
 * WhatsApp desde la lista de lecturas.
 */
@ApplicationScoped
public class Circulares {

    /** Lo que se muestra en el panel; las más viejas siguen en la base. */
    static final int MAXIMO_LISTADO = 100;

    public List<CircularDto> listar(Negocio n, Usuario soloDe) {
        List<Circular> lista = soloDe == null
                ? Circular.<Circular>find("negocio = ?1 order by publicada desc, id desc", n).page(0, MAXIMO_LISTADO).list()
                : Circular.<Circular>find("negocio = ?1 and usuario = ?2 order by publicada desc, id desc", n, soloDe)
                        .page(0, MAXIMO_LISTADO).list();
        return lista.stream().map(Circulares::dto).toList();
    }

    public CircularDto publicar(Negocio n, NuevaCircular e, Usuario quien) {
        Circular c = new Circular();
        c.negocio = n;
        c.titulo = e.titulo().trim();
        c.cuerpo = e.cuerpo().trim();
        c.alcance = e.alcance() == null ? "" : e.alcance().trim().toUpperCase();
        switch (c.alcance) {
            case Circular.ESCUELA -> {
            }
            case Circular.NIVEL -> c.nivel = Nivel.de(e.nivel());
            case Circular.GRUPO -> {
                if (e.grupoId() == null) {
                    throw Errores.de(Status.BAD_REQUEST, "Elige el grupo.");
                }
                c.grupo = ConfiguracionEscolar.grupo(n, e.grupoId());
            }
            case Circular.ALUMNO -> {
                if (e.alumnoId() == null) {
                    throw Errores.de(Status.BAD_REQUEST, "Elige al alumno.");
                }
                c.alumno = ControlDeAlumnos.alumno(n, e.alumnoId());
            }
            default -> throw Errores.de(Status.BAD_REQUEST, "Elige a quién va dirigida: escuela, nivel, grupo o alumno.");
        }
        c.usuario = quien;
        c.publicada = Instant.now();
        c.persist();
        Bitacora.anotar(quien, n, ConfiguracionEscolar.ENTIDAD, c.id, "Publicó la circular «" + c.titulo + "» para " + c.destino(), null);
        return dto(c);
    }

    public CircularDto retirar(Negocio n, Long id, Usuario quien) {
        Circular c = circular(n, id);
        if (c.retirada == null) {
            c.retirada = Instant.now();
            Bitacora.anotar(quien, n, ConfiguracionEscolar.ENTIDAD, c.id, "Retiró la circular «" + c.titulo + "»", null);
        }
        return dto(c);
    }

    public DetalleCircular detalle(Negocio n, Long id) {
        Circular c = circular(n, id);
        Map<Long, Instant> leidas = CircularLectura.<CircularLectura>list("circular", c).stream()
                .collect(Collectors.toMap(l -> l.tutor.id, l -> l.leida, (a, b) -> a));
        Map<Long, List<AlumnoTutor>> porTutor = new LinkedHashMap<>();
        destinatarios(c).forEach(at -> porTutor.computeIfAbsent(at.tutor.id, k -> new ArrayList<>()).add(at));
        List<LecturaDto> lecturas = porTutor.values().stream().map(ats -> {
            Tutor t = ats.get(0).tutor;
            String alumnos = ats.stream().map(at -> at.alumno.nombreCompleto()).distinct().collect(Collectors.joining(", "));
            return new LecturaDto(t.id, t.nombre, t.telefono, alumnos, t.cliente != null, leidas.get(t.id));
        }).sorted(Comparator.comparing((LecturaDto l) -> l.leida() != null).thenComparing(LecturaDto::tutor)).toList();
        return new DetalleCircular(dto(c), lecturas);
    }

    static Circular circular(Negocio n, Long id) {
        return Circular.<Circular>find("id = ?1 and negocio = ?2", id, n).firstResultOptional()
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe esa circular."));
    }

    /** Tutor-alumno a quienes va la circular: alumnos activos, y para nivel y grupo, inscritos en el ciclo actual. */
    static List<AlumnoTutor> destinatarios(Circular c) {
        String base = "select at from AlumnoTutor at join fetch at.tutor join fetch at.alumno a "
                + "where a.negocio = ?1 and a.estado = ?2";
        return switch (c.alcance) {
            case Circular.ALUMNO -> AlumnoTutor.<AlumnoTutor>find(base + " and a = ?3", c.negocio, Alumno.ACTIVO, c.alumno).list();
            case Circular.NIVEL -> AlumnoTutor.<AlumnoTutor>find(base + " and exists (select 1 from Inscripcion i where i.alumno = a "
                    + "and i.ciclo.actual = true and i.estado = ?3 and i.grupo.nivel = ?4)", c.negocio, Alumno.ACTIVO,
                    Inscripcion.INSCRITO, c.nivel).list();
            case Circular.GRUPO -> AlumnoTutor.<AlumnoTutor>find(base + " and exists (select 1 from Inscripcion i where i.alumno = a "
                    + "and i.estado = ?3 and i.grupo = ?4)", c.negocio, Alumno.ACTIVO, Inscripcion.INSCRITO, c.grupo).list();
            default -> AlumnoTutor.<AlumnoTutor>find(base, c.negocio, Alumno.ACTIVO).list();
        };
    }

    static CircularDto dto(Circular c) {
        List<AlumnoTutor> para = destinatarios(c);
        Set<Tutor> tutores = para.stream().map(at -> at.tutor).collect(Collectors.toSet());
        long conAcceso = tutores.stream().filter(t -> t.cliente != null).count();
        long leidas = CircularLectura.count("circular", c);
        return new CircularDto(c.id, c.titulo, c.cuerpo, c.alcance, c.nivel == null ? null : c.nivel.name(),
                c.grupo == null ? null : c.grupo.id, c.alumno == null ? null : c.alumno.id, c.destino(),
                c.usuario == null ? null : c.usuario.nombre, c.publicada, c.retirada, tutores.size(), conAcceso, leidas);
    }

    // ---------------------------------------------------------------- Del lado de los padres

    /**
     * Las circulares vigentes para los hijos del tutor, desde el inicio del ciclo actual de cada
     * escuela (o el último año, si la escuela no tiene ciclo), las más nuevas primero.
     */
    List<AvisoParaPadres> paraPadres(List<AlumnoTutor> lazos) {
        Map<Long, AvisoParaPadres> avisos = new LinkedHashMap<>();
        Map<Long, Optional<CicloEscolar>> ciclos = new HashMap<>();
        for (AlumnoTutor at : lazos) {
            Alumno a = at.alumno;
            Negocio n = a.negocio;
            Optional<CicloEscolar> ciclo = ciclos.computeIfAbsent(n.id, k -> CicloEscolar.actualDe(n));
            LocalDate desde = ciclo.map(x -> x.inicio).orElse(Hora.hoy().minusYears(1));
            Grupo grupo = ciclo.flatMap(x -> Inscripcion.de(a, x)).filter(i -> Inscripcion.INSCRITO.equals(i.estado))
                    .map(i -> i.grupo).orElse(null);
            List<Circular> suyas = Circular.<Circular>find("negocio = ?1 and retirada is null and publicada >= ?2 "
                    + "order by publicada desc, id desc", n, desde.atStartOfDay(Hora.ZONA).toInstant()).list();
            Map<Long, Instant> cuando = CircularLectura.<CircularLectura>list("tutor = ?1", at.tutor).stream()
                    .collect(Collectors.toMap(l -> l.circular.id, l -> l.leida, (x, y) -> x));
            for (Circular c : suyas) {
                if (!aplica(c, a, grupo)) {
                    continue;
                }
                AvisoParaPadres previo = avisos.get(c.id);
                List<String> alumnos = new ArrayList<>(previo == null ? List.of() : previo.alumnos());
                alumnos.add(a.nombreCompleto());
                avisos.put(c.id, new AvisoParaPadres(c.id, n.nombre, c.titulo, c.cuerpo, c.destino(), c.publicada,
                        cuando.get(c.id), alumnos));
            }
        }
        return avisos.values().stream()
                .sorted(Comparator.comparing(AvisoParaPadres::publicada).reversed().thenComparing(AvisoParaPadres::id))
                .toList();
    }

    private static boolean aplica(Circular c, Alumno a, Grupo grupo) {
        return switch (c.alcance) {
            case Circular.ESCUELA -> true;
            case Circular.NIVEL -> grupo != null && grupo.nivel == c.nivel;
            case Circular.GRUPO -> grupo != null && grupo.id.equals(c.grupo.id);
            case Circular.ALUMNO -> c.alumno.id.equals(a.id);
            default -> false;
        };
    }

    /** Acuse de lectura de cada tutor ligado del cliente al que le toca la circular. */
    void marcarLeida(List<AlumnoTutor> lazos, Long circularId) {
        List<AvisoParaPadres> suyas = paraPadres(lazos);
        if (suyas.stream().noneMatch(x -> x.id().equals(circularId))) {
            throw Errores.de(Status.NOT_FOUND, "No existe esa circular.");
        }
        Circular c = Circular.findById(circularId);
        lazos.stream().map(at -> at.tutor).filter(t -> t.negocio.id.equals(c.negocio.id)).distinct().forEach(t -> {
            if (CircularLectura.count("circular = ?1 and tutor = ?2", c, t) == 0) {
                CircularLectura l = new CircularLectura();
                l.circular = c;
                l.tutor = t;
                l.leida = Instant.now();
                l.persist();
            }
        });
    }
}
