package mx.sierrasurenlinea.modulos.escolar;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.EdicionAlumno;
import mx.sierrasurenlinea.modulos.escolar.EscolarDtos.EdicionTutor;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.comun.Telefonos;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static mx.sierrasurenlinea.modulos.escolar.ConfiguracionEscolar.ENTIDAD;

/**
 * Alta masiva de alumnos desde un CSV (Excel → Guardar como CSV), para dar de alta una escuela en
 * minutos. Primero se revisa todo el archivo sin guardar nada (vista previa). Si hay errores no se guarda
 * nada, salvo que se pida guardar solo los renglones correctos. Un alumno cuya CURP ya está en la escuela se omite.
 *
 * <p>Columnas (el orden no importa; las obligatorias van marcadas):
 * nombre*, apellido_paterno*, apellido_materno, curp*, nivel, grado, grupo,
 * tutor_nombre, tutor_telefono, tutor_correo, parentesco. Nivel, grado y grupo inscriben al alumno
 * en ese grupo del ciclo actual; el tutor se agrega si viene su teléfono.
 */
@ApplicationScoped
public class ImportacionDeAlumnos {

    static final int MAXIMO_RENGLONES = 2000;
    static final List<String> OBLIGATORIAS = List.of("nombre", "apellido_paterno", "curp");

    @Inject
    ControlDeAlumnos alumnos;

    public record ErrorRenglon(int renglon, String mensaje) {
    }

    /** renglon = número de renglón en el archivo (el encabezado es el 1). */
    public record Resultado(int renglones, int nuevos, int omitidos, int inscritos, int conTutor,
                            List<ErrorRenglon> errores, boolean aplicado) {
    }

    /** Un renglón ya revisado, listo para guardarse. */
    record Renglon(int numero, EdicionAlumno alumno, Grupo grupo, EdicionTutor tutor) {
    }

    public Resultado importar(Negocio n, String csv, boolean confirmar, boolean soloCorrectos, Usuario quien) {
        List<List<String>> filas = Csv.leer(csv);
        if (filas.size() < 2) {
            throw Errores.de(Status.BAD_REQUEST, "El archivo no trae alumnos: necesita un encabezado y al menos un renglón.");
        }
        if (filas.size() - 1 > MAXIMO_RENGLONES) {
            throw Errores.de(Status.BAD_REQUEST, "Sube a lo más " + MAXIMO_RENGLONES + " alumnos por archivo.");
        }
        Map<String, Integer> columnas = columnas(filas.get(0));
        CicloEscolar actual = CicloEscolar.actualDe(n).orElse(null);

        List<ErrorRenglon> errores = new ArrayList<>();
        List<Renglon> nuevos = new ArrayList<>();
        Set<String> curpsDelArchivo = new HashSet<>();
        Map<Long, Integer> lugaresPedidos = new HashMap<>();
        int omitidos = 0;
        for (int i = 1; i < filas.size(); i++) {
            int numero = i + 1;
            Map<String, String> v = valores(columnas, filas.get(i));
            try {
                Renglon r = revisar(n, actual, numero, v);
                if (!curpsDelArchivo.add(Curp.validar(r.alumno().curp()))) {
                    throw Errores.de(Status.BAD_REQUEST, "La CURP " + r.alumno().curp() + " está repetida en el archivo.");
                }
                if (Alumno.count("negocio = ?1 and curp = ?2", n, Curp.validar(r.alumno().curp())) > 0) {
                    omitidos++;
                    continue;
                }
                if (r.grupo() != null) {
                    int pedidos = lugaresPedidos.merge(r.grupo().id, 1, Integer::sum);
                    if (r.grupo().cupo != null && Inscripcion.inscritosEn(r.grupo()) + pedidos > r.grupo().cupo) {
                        throw Errores.de(Status.CONFLICT, "El grupo " + r.grupo().etiqueta() + " ya no tiene lugar (cupo "
                                + r.grupo().cupo + ").");
                    }
                }
                nuevos.add(r);
            } catch (WebApplicationException e) {
                errores.add(new ErrorRenglon(numero, mensaje(e)));
            }
        }

        int inscritos = (int) nuevos.stream().filter(r -> r.grupo() != null).count();
        int conTutor = (int) nuevos.stream().filter(r -> r.tutor() != null).count();
        boolean aplicar = confirmar && (errores.isEmpty() || (soloCorrectos && !nuevos.isEmpty()));
        if (aplicar) {
            for (Renglon r : nuevos) {
                Long id = alumnos.crear(n, r.alumno(), quien).id();
                if (r.tutor() != null) {
                    alumnos.agregarTutor(n, id, r.tutor(), quien);
                }
                if (r.grupo() != null) {
                    alumnos.inscribir(n, id, r.grupo().id, quien);
                }
            }
            Bitacora.anotar(quien, n, ENTIDAD, n.id, "Importó " + nuevos.size() + " alumnos desde un archivo",
                    inscritos + " inscritos · " + omitidos + " ya estaban"
                            + (errores.isEmpty() ? "" : " · " + errores.size() + " con errores sin guardar"));
        }
        return new Resultado(filas.size() - 1, nuevos.size(), omitidos, inscritos, conTutor, errores, aplicar);
    }

    /** Revisa un renglón sin guardar nada; falla con el primer problema que encuentre. */
    static Renglon revisar(Negocio n, CicloEscolar actual, int numero, Map<String, String> v) {
        for (String c : OBLIGATORIAS) {
            if (v.get(c).isEmpty()) {
                throw Errores.de(Status.BAD_REQUEST, "Falta " + c.replace('_', ' ') + ".");
            }
        }
        String curp = Curp.validar(v.get("curp"));
        ControlDeAlumnos.fechaNacimiento(curp, null);
        EdicionAlumno alumno = new EdicionAlumno(v.get("nombre"), v.get("apellido_paterno"),
                v.get("apellido_materno").isEmpty() ? null : v.get("apellido_materno"), curp, null);
        if (alumno.nombre().length() > 60 || alumno.apellidoPaterno().length() > 40
                || (alumno.apellidoMaterno() != null && alumno.apellidoMaterno().length() > 40)) {
            throw Errores.de(Status.BAD_REQUEST, "El nombre o los apellidos son demasiado largos.");
        }
        return new Renglon(numero, alumno, grupo(n, actual, v), tutor(v));
    }

    private static Grupo grupo(Negocio n, CicloEscolar actual, Map<String, String> v) {
        String nivel = v.get("nivel");
        String grado = v.get("grado");
        String nombre = v.get("grupo");
        if (nivel.isEmpty() && grado.isEmpty() && nombre.isEmpty()) {
            return null;
        }
        if (nivel.isEmpty() || grado.isEmpty() || nombre.isEmpty()) {
            throw Errores.de(Status.BAD_REQUEST, "Para inscribirlo llena nivel, grado y grupo (o deja los tres vacíos).");
        }
        if (actual == null) {
            throw Errores.de(Status.CONFLICT, "La escuela todavía no tiene ciclo actual para inscribir.");
        }
        Nivel nv = Nivel.de(nivel);
        int g;
        try {
            g = Integer.parseInt(grado.replaceAll("[^0-9]", ""));
        } catch (NumberFormatException e) {
            throw Errores.de(Status.BAD_REQUEST, "El grado «" + grado + "» no es un número.");
        }
        String grupo = ConfiguracionEscolar.nombreGrupo(nombre);
        return Grupo.<Grupo>find("ciclo = ?1 and nivel = ?2 and grado = ?3 and nombre = ?4 and activo = true",
                        actual, nv, g, grupo).firstResultOptional()
                .orElseThrow(() -> Errores.de(Status.BAD_REQUEST, "No existe el grupo " + nv.nombre + " " + g + ".º " + grupo
                        + " en el ciclo " + actual.nombre + "."));
    }

    private static EdicionTutor tutor(Map<String, String> v) {
        String telefono = v.get("tutor_telefono");
        if (telefono.isEmpty()) {
            return null;
        }
        String nombre = v.get("tutor_nombre");
        if (nombre.isEmpty()) {
            throw Errores.de(Status.BAD_REQUEST, "Falta el nombre del tutor.");
        }
        Telefonos.whatsapp(telefono);
        String parentesco = ControlDeAlumnos.parentesco(v.get("parentesco").isEmpty() ? "TUTOR" : v.get("parentesco"));
        String correo = v.get("tutor_correo");
        if (!correo.isEmpty() && !correo.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw Errores.de(Status.BAD_REQUEST, "El correo del tutor no es válido.");
        }
        return new EdicionTutor(nombre, telefono, correo.isEmpty() ? null : correo, parentesco, false);
    }

    /** Posición de cada columna conocida; falla si falta una obligatoria. */
    static Map<String, Integer> columnas(List<String> encabezado) {
        Map<String, Integer> m = new HashMap<>();
        for (int i = 0; i < encabezado.size(); i++) {
            m.putIfAbsent(Csv.columna(encabezado.get(i)), i);
        }
        List<String> faltan = OBLIGATORIAS.stream().filter(c -> !m.containsKey(c)).toList();
        if (!faltan.isEmpty()) {
            throw Errores.de(Status.BAD_REQUEST, "Al archivo le faltan las columnas: " + String.join(", ", faltan) + ".");
        }
        return m;
    }

    /** Los valores del renglón por nombre de columna; una columna ausente o vacía da "". */
    static Map<String, String> valores(Map<String, Integer> columnas, List<String> fila) {
        Map<String, String> v = new HashMap<>();
        for (String c : List.of("nombre", "apellido_paterno", "apellido_materno", "curp", "nivel", "grado", "grupo",
                "tutor_nombre", "tutor_telefono", "tutor_correo", "parentesco")) {
            Integer i = columnas.get(c);
            v.put(c, i == null || i >= fila.size() ? "" : fila.get(i).trim());
        }
        return v;
    }

    static String mensaje(WebApplicationException e) {
        Object cuerpo = e.getResponse().getEntity();
        return cuerpo instanceof Errores.Mensaje m ? m.mensaje() : "Renglón no válido.";
    }
}
