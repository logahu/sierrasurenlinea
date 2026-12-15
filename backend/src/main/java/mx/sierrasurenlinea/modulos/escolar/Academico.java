package mx.sierrasurenlinea.modulos.escolar;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.Boleta;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.CalificacionCapturada;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.CapturaCalificaciones;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.EdicionMateria;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.EdicionPeriodo;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.Falta;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.GuardarAsistencia;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.GuardarCalificaciones;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.MateriaDto;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.PaseDeLista;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.PeriodoDto;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.RegistroAsistencia;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.RenglonAsistencia;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.RenglonBoleta;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.RenglonCalificacion;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.ResumenAsistencia;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.comun.Hora;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import static mx.sierrasurenlinea.modulos.escolar.ConfiguracionEscolar.ENTIDAD;

/**
 * Lo académico de una escuela: materias por grado, periodos de evaluación, captura de calificaciones
 * y pase de lista por grupo, boleta del alumno y faltas del día. Corre en la transacción de quien llama.
 */
@ApplicationScoped
public class Academico {

    // ---------------------------------------------------------------- Materias

    public List<MateriaDto> materias(Negocio n, String nivel, Integer grado) {
        StringBuilder q = new StringBuilder("negocio = :n");
        Map<String, Object> p = new HashMap<>(Map.of("n", n));
        if (nivel != null && !nivel.isBlank()) {
            q.append(" and nivel = :nivel");
            p.put("nivel", Nivel.de(nivel));
        }
        if (grado != null) {
            q.append(" and grado = :grado");
            p.put("grado", grado);
        }
        return Materia.<Materia>list(q + " order by nivel, grado, orden, nombre", p).stream().map(MateriaDto::de).toList();
    }

    public MateriaDto crearMateria(Negocio n, EdicionMateria e, Usuario quien) {
        Materia m = new Materia();
        m.negocio = n;
        aplicar(n, m, e);
        m.persist();
        Bitacora.anotar(quien, n, ENTIDAD, m.id, "Agregó la materia " + m.nombre, m.nivel.nombre + " " + m.grado + ".º");
        return MateriaDto.de(m);
    }

    public MateriaDto editarMateria(Negocio n, Long id, EdicionMateria e, Usuario quien) {
        Materia m = materia(n, id);
        aplicar(n, m, e);
        Bitacora.anotar(quien, n, ENTIDAD, m.id, "Editó la materia " + m.nombre,
                m.nivel.nombre + " " + m.grado + ".º" + (m.activa ? "" : " · desactivada"));
        return MateriaDto.de(m);
    }

    private static void aplicar(Negocio n, Materia m, EdicionMateria e) {
        Nivel nivel = Nivel.de(e.nivel());
        nivel.validarGrado(e.grado());
        String nombre = ControlDeAlumnos.texto(e.nombre());
        long repetidas = m.id == null
                ? Materia.count("negocio = ?1 and nivel = ?2 and grado = ?3 and lower(nombre) = lower(?4)", n, nivel, e.grado(), nombre)
                : Materia.count("negocio = ?1 and nivel = ?2 and grado = ?3 and lower(nombre) = lower(?4) and id <> ?5",
                        n, nivel, e.grado(), nombre, m.id);
        if (repetidas > 0) {
            throw Errores.de(Status.CONFLICT, "Ya existe " + nombre + " en " + nivel.nombre + " " + e.grado() + ".º.");
        }
        m.nivel = nivel;
        m.grado = e.grado();
        m.nombre = nombre;
        m.orden = e.orden();
        m.activa = e.activa();
    }

    static Materia materia(Negocio n, Long id) {
        Materia m = Materia.findById(id);
        if (m == null || !m.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe esa materia.");
        }
        return m;
    }

    // ---------------------------------------------------------------- Periodos

    /** Periodos de un ciclo; sin ciclo, los del actual. */
    public List<PeriodoDto> periodos(Negocio n, Long cicloId) {
        CicloEscolar c = cicloId == null ? CicloEscolar.actualDe(n).orElse(null) : ConfiguracionEscolar.ciclo(n, cicloId);
        return c == null ? List.of() : PeriodoEscolar.delCiclo(c).stream().map(PeriodoDto::de).toList();
    }

    public PeriodoDto crearPeriodo(Negocio n, EdicionPeriodo e, Usuario quien) {
        CicloEscolar c = cicloActual(n);
        PeriodoEscolar p = new PeriodoEscolar();
        p.negocio = n;
        p.ciclo = c;
        aplicar(p, e);
        p.persist();
        Bitacora.anotar(quien, n, ENTIDAD, p.id, "Agregó el periodo " + p.nombre, "Ciclo " + c.nombre);
        return PeriodoDto.de(p);
    }

    public PeriodoDto editarPeriodo(Negocio n, Long id, EdicionPeriodo e, Usuario quien) {
        PeriodoEscolar p = periodo(n, id);
        boolean estabaCerrado = p.cerrado;
        aplicar(p, e);
        String accion = p.cerrado && !estabaCerrado ? "Cerró el periodo " : !p.cerrado && estabaCerrado ? "Reabrió el periodo " : "Editó el periodo ";
        Bitacora.anotar(quien, n, ENTIDAD, p.id, accion + p.nombre, "Ciclo " + p.ciclo.nombre);
        return PeriodoDto.de(p);
    }

    /** Los tres trimestres del ciclo actual, repartiendo sus fechas en partes iguales. Solo si no tiene periodos. */
    public List<PeriodoDto> crearTrimestres(Negocio n, Usuario quien) {
        CicloEscolar c = cicloActual(n);
        if (PeriodoEscolar.count("ciclo = ?1", c) > 0) {
            throw Errores.de(Status.CONFLICT, "El ciclo " + c.nombre + " ya tiene periodos.");
        }
        long dias = ChronoUnit.DAYS.between(c.inicio, c.fin) + 1;
        LocalDate inicio = c.inicio;
        for (int i = 1; i <= 3; i++) {
            LocalDate fin = i == 3 ? c.fin : c.inicio.plusDays(dias * i / 3 - 1);
            PeriodoEscolar p = new PeriodoEscolar();
            p.negocio = n;
            p.ciclo = c;
            p.nombre = (i == 1 ? "1er" : i == 2 ? "2.º" : "3er") + " trimestre";
            p.orden = i;
            p.inicio = inicio;
            p.fin = fin;
            p.persist();
            inicio = fin.plusDays(1);
        }
        Bitacora.anotar(quien, n, ENTIDAD, c.id, "Creó los trimestres del ciclo " + c.nombre, null);
        return periodos(n, c.id);
    }

    private static void aplicar(PeriodoEscolar p, EdicionPeriodo e) {
        if (e.fin().isBefore(e.inicio())) {
            throw Errores.de(Status.BAD_REQUEST, "El periodo debe terminar después de empezar.");
        }
        if (e.inicio().isBefore(p.ciclo.inicio) || e.fin().isAfter(p.ciclo.fin)) {
            throw Errores.de(Status.BAD_REQUEST, "El periodo debe quedar dentro del ciclo " + p.ciclo.nombre
                    + " (" + p.ciclo.inicio + " a " + p.ciclo.fin + ").");
        }
        String nombre = ControlDeAlumnos.texto(e.nombre());
        long repetidos = p.id == null ? PeriodoEscolar.count("ciclo = ?1 and nombre = ?2", p.ciclo, nombre)
                : PeriodoEscolar.count("ciclo = ?1 and nombre = ?2 and id <> ?3", p.ciclo, nombre, p.id);
        if (repetidos > 0) {
            throw Errores.de(Status.CONFLICT, "Ya existe el periodo " + nombre + ".");
        }
        p.nombre = nombre;
        p.orden = e.orden();
        p.inicio = e.inicio();
        p.fin = e.fin();
        p.cerrado = e.cerrado();
    }

    static PeriodoEscolar periodo(Negocio n, Long id) {
        PeriodoEscolar p = PeriodoEscolar.findById(id);
        if (p == null || !p.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese periodo.");
        }
        return p;
    }

    private static CicloEscolar cicloActual(Negocio n) {
        return CicloEscolar.actualDe(n).orElseThrow(() -> Errores.de(Status.CONFLICT, "La escuela todavía no tiene ciclo actual."));
    }

    // ---------------------------------------------------------------- Calificaciones

    public CapturaCalificaciones captura(Negocio n, Long grupoId, Long materiaId, Long periodoId) {
        Grupo g = ConfiguracionEscolar.grupo(n, grupoId);
        Materia m = materiaDelGrupo(n, g, materiaId);
        PeriodoEscolar p = periodoDelGrupo(n, g, periodoId);
        Map<Long, Calificacion> capturadas = new HashMap<>();
        Calificacion.<Calificacion>list("inscripcion.grupo = ?1 and materia = ?2 and periodo = ?3", g, m, p)
                .forEach(c -> capturadas.put(c.inscripcion.alumno.id, c));
        List<RenglonCalificacion> renglones = inscritos(g).stream().map(i -> {
            Calificacion c = capturadas.get(i.alumno.id);
            return new RenglonCalificacion(i.alumno.id, nombreDeLista(i.alumno), c == null ? null : c.valor,
                    c == null ? null : c.observacion);
        }).toList();
        return new CapturaCalificaciones(g.id, g.etiqueta(), m.id, m.nombre, p.id, p.nombre, p.cerrado, g.nivel != Nivel.PREESCOLAR,
                renglones);
    }

    /** Guarda las calificaciones de un grupo en una materia y un periodo. Vacía y sin observación = se borra. */
    public CapturaCalificaciones guardarCalificaciones(Negocio n, Long grupoId, GuardarCalificaciones e, Usuario quien) {
        Grupo g = ConfiguracionEscolar.grupo(n, grupoId);
        Materia m = materiaDelGrupo(n, g, e.materiaId());
        PeriodoEscolar p = periodoDelGrupo(n, g, e.periodoId());
        if (p.cerrado) {
            throw Errores.de(Status.CONFLICT, "El periodo " + p.nombre + " está cerrado; reábrelo para cambiar calificaciones.");
        }
        Map<Long, Inscripcion> porAlumno = new HashMap<>();
        inscritos(g).forEach(i -> porAlumno.put(i.alumno.id, i));
        int guardadas = 0;
        for (CalificacionCapturada c : e.calificaciones()) {
            Inscripcion i = porAlumno.get(c.alumnoId());
            if (i == null) {
                throw Errores.de(Status.BAD_REQUEST, "El alumno " + c.alumnoId() + " no está inscrito en " + g.etiqueta() + ".");
            }
            BigDecimal valor = ReglasAcademicas.valor(c.valor());
            if (valor != null && g.nivel == Nivel.PREESCOLAR) {
                throw Errores.de(Status.BAD_REQUEST, "En preescolar no hay calificaciones numéricas: escribe una observación.");
            }
            String obs = c.observacion() == null || c.observacion().isBlank() ? null : c.observacion().trim();
            Calificacion cal = Calificacion.<Calificacion>find("inscripcion = ?1 and materia = ?2 and periodo = ?3", i, m, p)
                    .firstResult();
            if (valor == null && obs == null) {
                if (cal != null) {
                    cal.delete();
                }
                continue;
            }
            if (cal == null) {
                cal = new Calificacion();
                cal.inscripcion = i;
                cal.materia = m;
                cal.periodo = p;
            }
            cal.valor = valor;
            cal.observacion = obs;
            cal.usuario = quien;
            cal.actualizado = Instant.now();
            cal.persist();
            guardadas++;
        }
        Bitacora.anotar(quien, n, ENTIDAD, g.id, "Capturó calificaciones de " + m.nombre + " en " + g.etiqueta(),
                p.nombre + " · " + guardadas + " alumnos");
        return captura(n, grupoId, m.id, p.id);
    }

    private static Materia materiaDelGrupo(Negocio n, Grupo g, Long materiaId) {
        Materia m = materia(n, materiaId);
        if (m.nivel != g.nivel || m.grado != g.grado) {
            throw Errores.de(Status.BAD_REQUEST, m.nombre + " no es de " + g.nivel.nombre + " " + g.grado + ".º.");
        }
        return m;
    }

    private static PeriodoEscolar periodoDelGrupo(Negocio n, Grupo g, Long periodoId) {
        PeriodoEscolar p = periodo(n, periodoId);
        if (!p.ciclo.id.equals(g.ciclo.id)) {
            throw Errores.de(Status.BAD_REQUEST, "El periodo " + p.nombre + " no es del ciclo del grupo.");
        }
        return p;
    }

    private static List<Inscripcion> inscritos(Grupo g) {
        return Inscripcion.list("select i from Inscripcion i join fetch i.alumno where i.grupo = ?1 and i.estado = ?2"
                + " order by i.alumno.apellidoPaterno, i.alumno.apellidoMaterno, i.alumno.nombre", g, Inscripcion.INSCRITO);
    }

    /** "Pérez López Ana": como se pasa lista. */
    static String nombreDeLista(Alumno a) {
        return a.apellidoPaterno + (a.apellidoMaterno == null ? "" : " " + a.apellidoMaterno) + " " + a.nombre;
    }

    // ---------------------------------------------------------------- Asistencia

    public PaseDeLista paseDeLista(Negocio n, Long grupoId, LocalDate fecha) {
        Grupo g = ConfiguracionEscolar.grupo(n, grupoId);
        LocalDate dia = validarDia(g, fecha);
        Map<Long, AsistenciaEscolar> hechas = new HashMap<>();
        AsistenciaEscolar.<AsistenciaEscolar>list("inscripcion.grupo = ?1 and fecha = ?2", g, dia)
                .forEach(a -> hechas.put(a.inscripcion.alumno.id, a));
        List<RenglonAsistencia> renglones = inscritos(g).stream().map(i -> {
            AsistenciaEscolar a = hechas.get(i.alumno.id);
            return new RenglonAsistencia(i.alumno.id, nombreDeLista(i.alumno), a == null ? null : a.estado, a == null ? null : a.nota);
        }).toList();
        return new PaseDeLista(g.id, g.etiqueta(), dia, renglones);
    }

    /** Guarda el pase de lista de un día. Estado vacío = se borra lo capturado de ese alumno. */
    public PaseDeLista guardarAsistencia(Negocio n, Long grupoId, GuardarAsistencia e, Usuario quien) {
        Grupo g = ConfiguracionEscolar.grupo(n, grupoId);
        LocalDate dia = validarDia(g, e.fecha());
        Map<Long, Inscripcion> porAlumno = new HashMap<>();
        inscritos(g).forEach(i -> porAlumno.put(i.alumno.id, i));
        int faltas = 0;
        for (RegistroAsistencia r : e.registros()) {
            Inscripcion i = porAlumno.get(r.alumnoId());
            if (i == null) {
                throw Errores.de(Status.BAD_REQUEST, "El alumno " + r.alumnoId() + " no está inscrito en " + g.etiqueta() + ".");
            }
            String estado = r.estado() == null || r.estado().isBlank() ? null : r.estado().trim().toUpperCase(Locale.ROOT);
            if (estado != null && !AsistenciaEscolar.ESTADOS.contains(estado)) {
                throw Errores.de(Status.BAD_REQUEST, "La asistencia debe ser PRESENTE, FALTA, RETARDO o JUSTIFICADA.");
            }
            AsistenciaEscolar a = AsistenciaEscolar.<AsistenciaEscolar>find("inscripcion = ?1 and fecha = ?2", i, dia).firstResult();
            if (estado == null) {
                if (a != null) {
                    a.delete();
                }
                continue;
            }
            if (a == null) {
                a = new AsistenciaEscolar();
                a.inscripcion = i;
                a.fecha = dia;
            }
            a.estado = estado;
            a.nota = r.nota() == null || r.nota().isBlank() ? null : r.nota().trim();
            a.usuario = quien;
            a.actualizado = Instant.now();
            a.persist();
            if (AsistenciaEscolar.FALTA.equals(estado)) {
                faltas++;
            }
        }
        Bitacora.anotar(quien, n, ENTIDAD, g.id, "Pasó lista en " + g.etiqueta(), dia + " · " + faltas + " faltas");
        return paseDeLista(n, grupoId, dia);
    }

    /** El día de la lista: hoy si no se dice; nunca futuro y dentro del ciclo del grupo. */
    private static LocalDate validarDia(Grupo g, LocalDate fecha) {
        LocalDate hoy = Hora.hoy();
        LocalDate dia = fecha == null ? hoy : fecha;
        if (dia.isAfter(hoy)) {
            throw Errores.de(Status.BAD_REQUEST, "No se puede pasar lista de un día que no ha llegado.");
        }
        if (dia.isBefore(g.ciclo.inicio) || dia.isAfter(g.ciclo.fin)) {
            throw Errores.de(Status.BAD_REQUEST, "El " + dia + " no es del ciclo " + g.ciclo.nombre + ".");
        }
        return dia;
    }

    /** Faltas (y retardos) de un día en toda la escuela, con el tutor que paga para avisarle. */
    public List<Falta> faltas(Negocio n, LocalDate fecha) {
        LocalDate dia = fecha == null ? Hora.hoy() : fecha;
        List<AsistenciaEscolar> lista = AsistenciaEscolar.list("select a from AsistenciaEscolar a join fetch a.inscripcion i"
                + " join fetch i.alumno join fetch i.grupo where i.negocio = ?1 and a.fecha = ?2 and a.estado in (?3, ?4)"
                + " order by i.grupo.nivel, i.grupo.grado, i.grupo.nombre, i.alumno.apellidoPaterno", n, dia,
                AsistenciaEscolar.FALTA, AsistenciaEscolar.RETARDO);
        List<Falta> faltas = new ArrayList<>();
        for (AsistenciaEscolar a : lista) {
            Alumno al = a.inscripcion.alumno;
            AlumnoTutor t = AlumnoTutor.<AlumnoTutor>find("alumno = ?1 order by paga desc, id", al).firstResult();
            faltas.add(new Falta(al.id, al.nombreCompleto(), a.inscripcion.grupo.etiqueta(), a.estado, a.nota,
                    t == null ? null : t.tutor.nombre, t == null ? null : t.tutor.telefono));
        }
        return faltas;
    }

    // ---------------------------------------------------------------- Boleta

    /** Boleta del alumno en un ciclo (sin ciclo: el actual): calificaciones por periodo, promedios y asistencia. */
    public Boleta boleta(Negocio n, Long alumnoId, Long cicloId) {
        Alumno a = ControlDeAlumnos.alumno(n, alumnoId);
        CicloEscolar c = cicloId == null ? cicloActual(n) : ConfiguracionEscolar.ciclo(n, cicloId);
        Inscripcion i = Inscripcion.de(a, c)
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, a.nombreCompleto() + " no estuvo inscrito en el ciclo " + c.nombre + "."));
        Grupo g = i.grupo;
        List<PeriodoEscolar> periodos = PeriodoEscolar.delCiclo(c);
        Map<String, Calificacion> cal = new HashMap<>();
        Calificacion.<Calificacion>list("inscripcion = ?1", i).forEach(x -> cal.put(x.materia.id + ":" + x.periodo.id, x));
        List<RenglonBoleta> materias = new ArrayList<>();
        for (Materia m : Materia.delGrupo(g)) {
            List<BigDecimal> valores = new ArrayList<>();
            List<String> obs = new ArrayList<>();
            for (PeriodoEscolar p : periodos) {
                Calificacion x = cal.get(m.id + ":" + p.id);
                valores.add(x == null ? null : x.valor);
                obs.add(x == null ? null : x.observacion);
            }
            materias.add(new RenglonBoleta(m.nombre, valores, ReglasAcademicas.promedio(valores),
                    obs.stream().allMatch(Objects::isNull) ? List.of() : obs));
        }
        BigDecimal general = ReglasAcademicas.promedio(materias.stream().map(RenglonBoleta::promedio).toList());
        Map<String, Long> cuenta = new HashMap<>();
        AsistenciaEscolar.<AsistenciaEscolar>list("inscripcion = ?1", i).forEach(x -> cuenta.merge(x.estado, 1L, Long::sum));
        ResumenAsistencia asistencia = new ResumenAsistencia(cuenta.getOrDefault(AsistenciaEscolar.PRESENTE, 0L),
                cuenta.getOrDefault(AsistenciaEscolar.FALTA, 0L), cuenta.getOrDefault(AsistenciaEscolar.RETARDO, 0L),
                cuenta.getOrDefault(AsistenciaEscolar.JUSTIFICADA, 0L));
        NivelEscolar nivel = NivelEscolar.de(n, g.nivel).orElse(null);
        return new Boleta(n.nombre, g.nivel.nombre, nivel == null ? null : nivel.rvoe, nivel == null ? null : nivel.cct, c.nombre,
                a.id, a.nombreCompleto(), a.curp, g.etiqueta(), g.nivel != Nivel.PREESCOLAR,
                periodos.stream().map(p -> p.nombre).toList(), materias, general, asistencia);
    }
}
