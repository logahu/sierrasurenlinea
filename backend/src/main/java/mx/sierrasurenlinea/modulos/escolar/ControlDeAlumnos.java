package mx.sierrasurenlinea.modulos.escolar;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.AlumnoDetalle;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.AlumnoResumen;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.EdicionAlumno;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.EdicionTutor;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.InscripcionDto;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.TutorDto;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.comun.Telefonos;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

import static mx.sierrasurenlinea.modulos.escolar.ConfiguracionEscolar.ENTIDAD;

/**
 * Expediente de los alumnos de una escuela: sus datos, sus tutores y su inscripción a un grupo.
 * Todo cambio queda en la bitácora. Corre en la transacción de quien llama.
 */
@ApplicationScoped
public class ControlDeAlumnos {

    private static final int MAXIMO_LISTA = 200;

    // ---------------------------------------------------------------- Búsqueda y expediente

    /** Alumnos por nombre o CURP, o los de un grupo; con su grupo en el ciclo actual. */
    public List<AlumnoResumen> buscar(Negocio n, String texto, Long grupoId) {
        CicloEscolar actual = CicloEscolar.actualDe(n).orElse(null);
        List<Alumno> alumnos;
        if (grupoId != null) {
            Grupo g = ConfiguracionEscolar.grupo(n, grupoId);
            alumnos = Alumno.<Alumno>list("select i.alumno from Inscripcion i where i.grupo = ?1 and i.estado = ?2"
                    + " order by i.alumno.apellidoPaterno, i.alumno.apellidoMaterno, i.alumno.nombre", g, Inscripcion.INSCRITO);
        } else {
            String q = texto == null ? "" : texto.trim().toLowerCase(Locale.ROOT);
            alumnos = Alumno.<Alumno>find("negocio = ?1 and (?2 = '' or lower(curp) like ?3"
                            + " or lower(concat(nombre, ' ', apellidoPaterno, ' ', coalesce(apellidoMaterno, ''))) like ?3)"
                            + " order by apellidoPaterno, apellidoMaterno, nombre", n, q, "%" + q + "%")
                    .page(0, MAXIMO_LISTA).list();
        }
        return alumnos.stream().map(a -> {
            Inscripcion i = actual == null ? null : Inscripcion.de(a, actual)
                    .filter(x -> Inscripcion.INSCRITO.equals(x.estado)).orElse(null);
            return new AlumnoResumen(a.id, a.nombreCompleto(), a.curp, a.estado,
                    i == null ? null : i.grupo.id, i == null ? null : i.grupo.etiqueta());
        }).toList();
    }

    public AlumnoDetalle detalle(Negocio n, Long id) {
        return detalle(alumno(n, id));
    }

    private static AlumnoDetalle detalle(Alumno a) {
        List<TutorDto> tutores = AlumnoTutor.<AlumnoTutor>list("alumno = ?1 order by paga desc, id", a).stream()
                .map(TutorDto::de).toList();
        List<InscripcionDto> inscripciones = Inscripcion.<Inscripcion>list("alumno = ?1 order by ciclo.inicio desc", a)
                .stream().map(InscripcionDto::de).toList();
        return new AlumnoDetalle(a.id, a.nombre, a.apellidoPaterno, a.apellidoMaterno, a.curp, a.fechaNacimiento,
                a.estado, tutores, inscripciones);
    }

    // ---------------------------------------------------------------- Alta y edición

    public AlumnoDetalle crear(Negocio n, EdicionAlumno e, Usuario quien) {
        Alumno a = new Alumno();
        a.negocio = n;
        aplicar(n, a, e);
        a.persist();
        Bitacora.anotar(quien, n, ENTIDAD, a.id, "Dio de alta al alumno " + a.nombreCompleto(), "CURP " + a.curp);
        return detalle(a);
    }

    public AlumnoDetalle editar(Negocio n, Long id, EdicionAlumno e, Usuario quien) {
        Alumno a = alumno(n, id);
        String antes = a.nombreCompleto() + " · " + a.curp;
        aplicar(n, a, e);
        a.actualizado = Instant.now();
        Bitacora.anotar(quien, n, ENTIDAD, a.id, "Editó al alumno " + a.nombreCompleto(), antes + " → " + a.curp);
        return detalle(a);
    }

    /** Copia los datos validados: CURP real y sin repetir, y fecha de nacimiento igual a la de la CURP. */
    static void aplicar(Negocio n, Alumno a, EdicionAlumno e) {
        String curp = Curp.validar(e.curp());
        LocalDate nacimiento = fechaNacimiento(curp, e.fechaNacimiento());
        long repetidas = a.id == null
                ? Alumno.count("negocio = ?1 and curp = ?2", n, curp)
                : Alumno.count("negocio = ?1 and curp = ?2 and id <> ?3", n, curp, a.id);
        if (repetidas > 0) {
            throw Errores.de(Status.CONFLICT, "Ya hay un alumno con la CURP " + curp + ".");
        }
        a.nombre = texto(e.nombre());
        a.apellidoPaterno = texto(e.apellidoPaterno());
        a.apellidoMaterno = e.apellidoMaterno() == null || e.apellidoMaterno().isBlank() ? null : texto(e.apellidoMaterno());
        a.curp = curp;
        a.fechaNacimiento = nacimiento;
    }

    static LocalDate fechaNacimiento(String curp, LocalDate capturada) {
        LocalDate deCurp = Curp.fechaDeNacimiento(curp);
        if (capturada != null && !capturada.equals(deCurp)) {
            throw Errores.de(Status.BAD_REQUEST,
                    "La fecha de nacimiento no coincide con la de la CURP (" + deCurp + ").");
        }
        return deCurp;
    }

    // ---------------------------------------------------------------- Tutores

    /**
     * Agrega un tutor al alumno. Si el teléfono ya es de un tutor de la escuela (un hermano ya
     * inscrito), se usa el mismo. Solo un tutor paga: marcar a uno quita la marca a los demás.
     */
    public AlumnoDetalle agregarTutor(Negocio n, Long alumnoId, EdicionTutor e, Usuario quien) {
        Alumno a = alumno(n, alumnoId);
        String parentesco = parentesco(e.parentesco());
        String telefono = Telefonos.whatsapp(e.telefono());
        Tutor t = Tutor.porTelefono(n, telefono).orElseGet(() -> {
            Tutor x = new Tutor();
            x.negocio = n;
            x.telefono = telefono;
            x.nombre = texto(e.nombre());
            x.correo = e.correo() == null || e.correo().isBlank() ? null : e.correo().trim().toLowerCase(Locale.ROOT);
            x.persist();
            return x;
        });
        AlumnoTutor at = AlumnoTutor.<AlumnoTutor>find("alumno = ?1 and tutor = ?2", a, t).firstResultOptional()
                .orElseGet(() -> {
                    AlumnoTutor x = new AlumnoTutor();
                    x.alumno = a;
                    x.tutor = t;
                    return x;
                });
        at.parentesco = parentesco;
        // El primer tutor paga aunque no se marque: alguien tiene que recibir los cobros.
        at.paga = e.paga() || AlumnoTutor.count("alumno = ?1 and paga = true and tutor <> ?2", a, t) == 0;
        if (at.paga) {
            AlumnoTutor.update("paga = false where alumno = ?1 and tutor <> ?2", a, t);
        }
        at.persist();
        Bitacora.anotar(quien, n, ENTIDAD, a.id, "Agregó a " + t.nombre + " como tutor de " + a.nombreCompleto(),
                parentesco + " · " + t.telefono + (at.paga ? " · paga" : ""));
        return detalle(a);
    }

    public AlumnoDetalle quitarTutor(Negocio n, Long alumnoId, Long tutorId, Usuario quien) {
        Alumno a = alumno(n, alumnoId);
        AlumnoTutor at = AlumnoTutor.<AlumnoTutor>find("alumno = ?1 and tutor.id = ?2", a, tutorId).firstResultOptional()
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "Esa persona no es tutor del alumno."));
        if (at.paga && AlumnoTutor.count("alumno = ?1", a) > 1) {
            throw Errores.de(Status.CONFLICT, "Primero marca a otro tutor como el que paga.");
        }
        at.delete();
        Bitacora.anotar(quien, n, ENTIDAD, a.id, "Quitó a " + at.tutor.nombre + " como tutor de " + a.nombreCompleto(), null);
        return detalle(a);
    }

    static String parentesco(String p) {
        String x = p == null ? "" : p.trim().toUpperCase(Locale.ROOT);
        if (!AlumnoTutor.PARENTESCOS.contains(x)) {
            throw Errores.de(Status.BAD_REQUEST, "El parentesco debe ser MADRE, PADRE, TUTOR u OTRO.");
        }
        return x;
    }

    // ---------------------------------------------------------------- Inscripción y baja

    /**
     * Inscribe al alumno en un grupo. Si ya estaba en otro grupo del mismo ciclo, es un cambio de
     * grupo. Respeta el cupo del grupo.
     */
    public AlumnoDetalle inscribir(Negocio n, Long alumnoId, Long grupoId, Usuario quien) {
        Alumno a = alumno(n, alumnoId);
        Grupo g = ConfiguracionEscolar.grupo(n, grupoId);
        if (!Alumno.ACTIVO.equals(a.estado)) {
            throw Errores.de(Status.CONFLICT, a.nombreCompleto() + " está dado de baja; reactívalo primero.");
        }
        if (!g.activo) {
            throw Errores.de(Status.CONFLICT, "El grupo " + g.etiqueta() + " está desactivado.");
        }
        Inscripcion i = Inscripcion.de(a, g.ciclo).orElse(null);
        boolean mismoGrupo = i != null && i.grupo.id.equals(g.id) && Inscripcion.INSCRITO.equals(i.estado);
        if (mismoGrupo) {
            return detalle(a);
        }
        if (g.cupo != null && Inscripcion.inscritosEn(g) >= g.cupo) {
            throw Errores.de(Status.CONFLICT, "El grupo " + g.etiqueta() + " ya está lleno (cupo " + g.cupo + ").");
        }
        String accion;
        if (i == null) {
            i = new Inscripcion();
            i.negocio = n;
            i.alumno = a;
            i.ciclo = g.ciclo;
            accion = "Inscribió a " + a.nombreCompleto() + " en " + g.etiqueta();
        } else {
            accion = "Cambió a " + a.nombreCompleto() + " de " + i.grupo.etiqueta() + " a " + g.etiqueta();
        }
        i.grupo = g;
        i.estado = Inscripcion.INSCRITO;
        i.actualizado = Instant.now();
        i.persist();
        Bitacora.anotar(quien, n, ENTIDAD, a.id, accion, "Ciclo " + g.ciclo.nombre);
        return detalle(a);
    }

    /** Da de baja al alumno y su inscripción del ciclo actual; su expediente se conserva. */
    public AlumnoDetalle baja(Negocio n, Long alumnoId, Usuario quien) {
        Alumno a = alumno(n, alumnoId);
        if (Alumno.BAJA.equals(a.estado)) {
            return detalle(a);
        }
        a.estado = Alumno.BAJA;
        a.actualizado = Instant.now();
        CicloEscolar.actualDe(n).flatMap(c -> Inscripcion.de(a, c)).ifPresent(i -> {
            i.estado = Inscripcion.BAJA;
            i.actualizado = Instant.now();
        });
        Bitacora.anotar(quien, n, ENTIDAD, a.id, "Dio de baja al alumno " + a.nombreCompleto(), null);
        return detalle(a);
    }

    /** Vuelve a activar a un alumno dado de baja (sin inscribirlo en ningún grupo). */
    public AlumnoDetalle reactivar(Negocio n, Long alumnoId, Usuario quien) {
        Alumno a = alumno(n, alumnoId);
        if (!Alumno.ACTIVO.equals(a.estado)) {
            a.estado = Alumno.ACTIVO;
            a.actualizado = Instant.now();
            Bitacora.anotar(quien, n, ENTIDAD, a.id, "Reactivó al alumno " + a.nombreCompleto(), null);
        }
        return detalle(a);
    }

    // ---------------------------------------------------------------- Apoyo

    static Alumno alumno(Negocio n, Long id) {
        Alumno a = Alumno.findById(id);
        if (a == null || !a.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese alumno.");
        }
        return a;
    }

    /** Sin espacios de más. */
    static String texto(String s) {
        return s.trim().replaceAll("\\s+", " ");
    }
}
