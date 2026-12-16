package mx.sierrasurenlinea.modulos.escolar;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.escolar.AcademicoDtos.Boleta;
import mx.sierrasurenlinea.modulos.escolar.CobranzaDtos.EstadoDeCuenta;
import mx.sierrasurenlinea.modulos.escolar.PortalDtos.AvisoParaPadres;
import mx.sierrasurenlinea.modulos.escolar.PortalDtos.HijoDto;
import mx.sierrasurenlinea.modulos.escolar.PortalDtos.InvitacionPortal;
import mx.sierrasurenlinea.modulos.escolar.PortalDtos.MiEscuela;
import mx.sierrasurenlinea.modulos.escolar.PortalDtos.PortalHijo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Portal de padres: la escuela invita a cada tutor con un código de un solo uso; el tutor lo escribe
 * en «Mi cuenta» del sitio y, si su cuenta tiene el mismo teléfono que el tutor, queda ligado. Desde
 * ahí ve, de cada hijo, la boleta del ciclo actual, la asistencia, el estado de cuenta y las circulares.
 *
 * <p>Se pide el código y no solo el teléfono porque las cuentas del sitio no verifican el teléfono:
 * cualquiera podría registrarse con el número de otro y ver los datos de sus hijos.
 */
@ApplicationScoped
public class PortalDePadres {

    public static final String LIGADO = "LIGADO";
    public static final String INVITADO = "INVITADO";
    static final Duration VIGENCIA = Duration.ofDays(7);
    /** Sin 0/O, 1/I/L: se dictan y se copian a mano. */
    private static final String ALFABETO = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final SecureRandom AZAR = new SecureRandom();

    @Inject
    Academico academico;

    @Inject
    Cobranza cobranza;

    @Inject
    Circulares circulares;

    @Inject
    PagosEnLineaEscolares pagos;

    @ConfigProperty(name = "sierrasur.sitio.url", defaultValue = "https://sierrasurenlinea.com.mx")
    String sitio;

    public static String estadoDelAcceso(Tutor t) {
        if (t.cliente != null) {
            return LIGADO;
        }
        return t.codigoHash != null && t.codigoVence != null && t.codigoVence.isAfter(Instant.now()) ? INVITADO : null;
    }

    // ---------------------------------------------------------------- La escuela

    /** Genera un código nuevo (el anterior deja de servir). Si el tutor ya estaba ligado, lo sigue estando hasta que se use. */
    public InvitacionPortal invitar(Negocio n, Long tutorId, Usuario quien) {
        Tutor t = tutor(n, tutorId);
        String codigo = nuevoCodigo();
        t.codigoHash = huella(codigo);
        t.codigoVence = Instant.now().plus(VIGENCIA);
        String enlace = sitio + "/cuenta/escuela?codigo=" + codigo;
        String mensaje = "Hola, " + t.nombre + ". " + n.nombre + " te invita a su portal de padres en Sierra Sur en Línea: "
                + "ahí verás calificaciones, asistencia, pagos y avisos. Crea tu cuenta con este teléfono y escribe el código "
                + codigo + " (vence en 7 días): " + enlace;
        Bitacora.anotar(quien, n, ConfiguracionEscolar.ENTIDAD, t.id, "Invitó a " + t.nombre + " al portal de padres", null);
        return new InvitacionPortal(t.id, t.nombre, t.telefono, codigo, t.codigoVence, enlace, mensaje);
    }

    /** Le quita el acceso al portal (y cualquier invitación pendiente). */
    public void quitarAcceso(Negocio n, Long tutorId, Usuario quien) {
        Tutor t = tutor(n, tutorId);
        t.cliente = null;
        t.vinculado = null;
        t.codigoHash = null;
        t.codigoVence = null;
        Bitacora.anotar(quien, n, ConfiguracionEscolar.ENTIDAD, t.id, "Quitó a " + t.nombre + " el acceso al portal de padres", null);
    }

    private static Tutor tutor(Negocio n, Long id) {
        return Tutor.<Tutor>find("id = ?1 and negocio = ?2", id, n).firstResultOptional()
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe ese tutor en la escuela."));
    }

    // ---------------------------------------------------------------- Los padres

    public MiEscuela vincular(Cliente c, String codigo) {
        String limpio = normalizar(codigo);
        Tutor t = limpio.length() != 8 ? null
                : Tutor.<Tutor>find("codigoHash = ?1", huella(limpio)).firstResult();
        if (t == null || t.codigoVence == null || t.codigoVence.isBefore(Instant.now())) {
            throw Errores.de(Status.BAD_REQUEST, "El código no es válido o ya venció. Pide uno nuevo a la escuela.");
        }
        if (c.telefono == null || !c.telefono.equals(Cliente.normalizarTelefono(t.telefono))) {
            throw Errores.de(Status.CONFLICT, "Este código es para el teléfono que la escuela tiene registrado ("
                    + oculto(t.telefono) + "). Entra con una cuenta de ese teléfono o pide a la escuela que lo actualice.");
        }
        t.cliente = c;
        t.vinculado = Instant.now();
        t.codigoHash = null;
        t.codigoVence = null;
        Bitacora.anotar(c, t.negocio, ConfiguracionEscolar.ENTIDAD, t.id, t.nombre + " entró al portal de padres", null);
        return miEscuela(c);
    }

    public MiEscuela miEscuela(Cliente c) {
        List<AlumnoTutor> lazos = lazos(c);
        List<AvisoParaPadres> avisos = circulares.paraPadres(lazos);
        List<HijoDto> hijos = lazos.stream().map(at -> hijo(at, avisos)).toList();
        return new MiEscuela(hijos, avisos);
    }

    public PortalHijo hijo(Cliente c, Long alumnoId) {
        AlumnoTutor at = lazos(c).stream().filter(x -> x.alumno.id.equals(alumnoId)).findFirst()
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No tienes acceso a ese alumno."));
        Negocio n = at.alumno.negocio;
        Boleta boleta = null;
        try {
            boleta = academico.boleta(n, alumnoId, null);
        } catch (WebApplicationException sinInscripcion) {
            // Sin ciclo actual o sin inscripción en él: no hay boleta que mostrar.
        }
        EstadoDeCuenta cuenta = cobranza.estadoDeCuenta(n, alumnoId);
        if (cuenta.cargos().isEmpty() && cuenta.pagos().isEmpty()) {
            cuenta = null;
        }
        List<AvisoParaPadres> avisos = circulares.paraPadres(List.of(at));
        return new PortalHijo(hijo(at, avisos), boleta, cuenta, avisos, cuenta != null && pagos.aceptaPagos(n));
    }

    /** Cobro en línea de los cargos elegidos del hijo; devuelve el token del cobro. */
    public String pagar(Cliente c, Long alumnoId, List<Long> cargos) {
        AlumnoTutor at = lazos(c).stream().filter(x -> x.alumno.id.equals(alumnoId)).findFirst()
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No tienes acceso a ese alumno."));
        return pagos.iniciar(c, at, cargos);
    }

    public void marcarLeida(Cliente c, Long circularId) {
        circulares.marcarLeida(lazos(c), circularId);
    }

    /** Los alumnos activos de los que el cliente es tutor ligado, en todas las escuelas. */
    static List<AlumnoTutor> lazos(Cliente c) {
        return AlumnoTutor.<AlumnoTutor>find(
                        "select at from AlumnoTutor at join fetch at.alumno a join fetch at.tutor t join fetch a.negocio "
                                + "where t.cliente = ?1 and a.estado = ?2 order by a.negocio.nombre, a.nombre", c, Alumno.ACTIVO)
                .list();
    }

    private static HijoDto hijo(AlumnoTutor at, List<AvisoParaPadres> avisos) {
        Alumno a = at.alumno;
        String grupo = CicloEscolar.actualDe(a.negocio).flatMap(ciclo -> Inscripcion.de(a, ciclo))
                .filter(i -> Inscripcion.INSCRITO.equals(i.estado)).map(i -> i.grupo.etiqueta()).orElse(null);
        long sinLeer = avisos.stream().filter(x -> x.leida() == null && x.alumnos().contains(a.nombreCompleto())).count();
        return new HijoDto(a.id, a.nombreCompleto(), a.negocio.nombre, a.negocio.slug, grupo, at.parentesco, sinLeer);
    }

    // ---------------------------------------------------------------- Lo que la cuenta guarda (Mis datos / borrar)

    public record HijoExportado(String escuela, String alumno, String tutor, Instant vinculado) {
    }

    List<HijoExportado> exportar(Cliente c) {
        Map<Long, HijoExportado> porAlumno = new LinkedHashMap<>();
        for (AlumnoTutor at : lazos(c)) {
            porAlumno.putIfAbsent(at.alumno.id, new HijoExportado(at.alumno.negocio.nombre, at.alumno.nombreCompleto(),
                    at.tutor.nombre, at.tutor.vinculado));
        }
        return new ArrayList<>(porAlumno.values());
    }

    /** Al borrar la cuenta, los tutores siguen en la escuela pero sin acceso al portal. */
    void desligar(Cliente c) {
        Tutor.update("cliente = null, vinculado = null where cliente = ?1", c);
    }

    // ---------------------------------------------------------------- Códigos

    static String nuevoCodigo() {
        StringBuilder sb = new StringBuilder(9);
        for (int i = 0; i < 8; i++) {
            if (i == 4) {
                sb.append('-');
            }
            sb.append(ALFABETO.charAt(AZAR.nextInt(ALFABETO.length())));
        }
        return sb.toString();
    }

    /** Mayúsculas, sin guiones ni espacios: «abcd 2345» vale igual que «ABCD-2345». */
    static String normalizar(String codigo) {
        return codigo == null ? "" : codigo.toUpperCase().replaceAll("[^A-Z0-9]", "");
    }

    static String huella(String codigo) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(normalizar(codigo).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static String oculto(String telefono) {
        return telefono == null || telefono.length() < 4 ? "—" : "termina en " + telefono.substring(telefono.length() - 4);
    }
}
