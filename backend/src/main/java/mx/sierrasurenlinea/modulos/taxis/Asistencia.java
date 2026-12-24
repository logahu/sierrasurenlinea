package mx.sierrasurenlinea.modulos.taxis;

import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Pase de lista, hora de comida y permisos de los choferes. Cada movimiento del día queda en
 * {@link MovimientoAsistencia}; el estado del chofer es el que deja su último movimiento.
 *
 * <pre>
 *   SIN_LISTA ──LLEGADA──▶ EN_SERVICIO ──COMIDA (1 al día, 1 h)──▶ COMIDA ──REGRESO──▶ EN_SERVICIO
 *       │                     │  └──PERMISO (con motivo)──▶ PERMISO ──REGRESO──┘
 *       │                     │  └──OCUPADO (pasaje de la calle o de una llamada)──▶ OCUPADO ──REGRESO──┘
 *       └──FALTA──▶ FALTA      └──SALIDA──▶ TERMINO
 *   FALTA y TERMINO vuelven a EN_SERVICIO con LLEGADA (llegó tarde o regresó).
 * </pre>
 *
 * La base pasa lista y marca faltas; la comida, el permiso, el ocupado, el regreso y la salida los puede
 * registrar el chofer o la base.
 */
public final class Asistencia {

    static final String ENTIDAD = "ASISTENCIA";
    static final int MINUTOS_COMIDA = 60;

    static final String LLEGADA = "LLEGADA";
    static final String FALTA = "FALTA";
    static final String COMIDA = "COMIDA";
    static final String PERMISO = "PERMISO";
    static final String OCUPADO = "OCUPADO";
    static final String REGRESO = "REGRESO";
    static final String SALIDA = "SALIDA";

    static final String SIN_LISTA = "SIN_LISTA";
    static final String EN_SERVICIO = "EN_SERVICIO";
    static final String TERMINO = "TERMINO";

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private Asistencia() {
    }

    public record Movimiento(String tipo, Instant hora, String motivo, String unidad, String registradoPor) {
        static Movimiento de(MovimientoAsistencia m) {
            return new Movimiento(m.tipo, m.hora, m.motivo, m.unidad == null ? null : m.unidad.numero,
                    m.registradoPor == null ? null : m.registradoPor.nombre);
        }
    }

    /**
     * Cómo está el chofer hoy. {@code comidaVence}: a qué hora debe regresar de comer;
     * {@code minutosExcedidos}: cuánto lleva pasado de esa hora (0 si no).
     */
    public record EstadoDia(String estado, Instant desde, String motivo, boolean comidaUsada, Instant comidaVence,
                            long minutosExcedidos, List<Movimiento> movimientos) {
    }

    /** Los movimientos de hoy del sitio, por chofer, en orden. */
    static Map<Long, List<MovimientoAsistencia>> delDia(Negocio n, LocalDate fecha) {
        return MovimientoAsistencia.<MovimientoAsistencia>list("negocio = ?1 and fecha = ?2 order by hora, id", n, fecha)
                .stream().collect(Collectors.groupingBy(m -> m.chofer.id));
    }

    static List<MovimientoAsistencia> delDia(Usuario chofer, LocalDate fecha) {
        return MovimientoAsistencia.list("chofer = ?1 and fecha = ?2 order by hora, id", chofer, fecha);
    }

    static EstadoDia estado(List<MovimientoAsistencia> movs, Instant ahora) {
        if (movs == null || movs.isEmpty()) {
            return new EstadoDia(SIN_LISTA, null, null, false, null, 0, List.of());
        }
        MovimientoAsistencia ultimo = movs.get(movs.size() - 1);
        boolean comidaUsada = movs.stream().anyMatch(m -> COMIDA.equals(m.tipo));
        String estado = switch (ultimo.tipo) {
            case LLEGADA, REGRESO -> EN_SERVICIO;
            case SALIDA -> TERMINO;
            default -> ultimo.tipo; // COMIDA, PERMISO, OCUPADO, FALTA
        };
        Instant vence = null;
        long excedidos = 0;
        if (COMIDA.equals(estado)) {
            vence = ultimo.hora.plus(Duration.ofMinutes(MINUTOS_COMIDA));
            excedidos = Math.max(0, Duration.between(vence, ahora).toMinutes());
        }
        return new EstadoDia(estado, ultimo.hora, ultimo.motivo, comidaUsada, vence, excedidos,
                movs.stream().map(Movimiento::de).toList());
    }

    /** Lo que se puede registrar desde ese estado; la base además pasa lista y marca faltas. */
    static List<String> permitidos(EstadoDia e, boolean esBase) {
        List<String> r = new ArrayList<>();
        switch (e.estado()) {
            case SIN_LISTA -> {
                if (esBase) {
                    r.add(LLEGADA);
                    r.add(FALTA);
                }
            }
            case FALTA, TERMINO -> {
                if (esBase) r.add(LLEGADA);
            }
            case EN_SERVICIO -> {
                r.add(OCUPADO);
                if (!e.comidaUsada()) r.add(COMIDA);
                r.add(PERMISO);
                r.add(SALIDA);
            }
            case COMIDA, PERMISO, OCUPADO -> r.add(REGRESO);
            default -> {
            }
        }
        return r;
    }

    /** Registra el movimiento si se puede desde el estado actual y lo anota en el historial. */
    static MovimientoAsistencia registrar(Negocio n, TaxiSitio sitio, Usuario chofer, TaxiUnidad unidad, String tipo,
                                          String motivo, Usuario quien, boolean esBase) {
        LocalDate hoy = mx.sierrasurenlinea.plataforma.comun.Hora.hoy();
        Instant ahora = Instant.now();
        List<MovimientoAsistencia> movs = delDia(chofer, hoy);
        EstadoDia e = estado(movs, ahora);
        if (!permitidos(e, esBase).contains(tipo)) {
            throw Errores.de(Status.CONFLICT, porQueNo(chofer, e, tipo, esBase));
        }
        if (COMIDA.equals(tipo) || PERMISO.equals(tipo) || OCUPADO.equals(tipo) || SALIDA.equals(tipo)) {
            Viaje.enCursoDe(chofer).ifPresent(v -> {
                throw Errores.de(Status.CONFLICT, chofer.nombre + " trae el viaje " + v.pedido.folio + ". Primero hay que terminarlo.");
            });
        }
        String m = motivo == null || motivo.isBlank() ? null : motivo.trim();
        if (PERMISO.equals(tipo) && m == null) {
            throw Errores.de(Status.BAD_REQUEST, "Escribe el motivo del permiso.");
        }
        MovimientoAsistencia nuevo = new MovimientoAsistencia();
        nuevo.negocio = n;
        nuevo.chofer = chofer;
        nuevo.unidad = unidad;
        nuevo.fecha = hoy;
        nuevo.tipo = tipo;
        nuevo.motivo = m;
        nuevo.hora = ahora;
        nuevo.registradoPor = quien;
        nuevo.persist();
        if (!LLEGADA.equals(tipo) && !REGRESO.equals(tipo) && !OCUPADO.equals(tipo)) {
            // Fuera de servicio: su ubicación deja de mostrarse. Ocupado sigue trabajando: la base lo ve.
            UbicacionChofer.borrar(chofer.id);
        }
        Bitacora.anotar(quien, n, ENTIDAD, chofer.id, accion(chofer, unidad, tipo), detalle(sitio, e, tipo, m, ahora));
        return nuevo;
    }

    /** Cómo le salió el servicio por fuera de la app (la parada, una llamada). Solo mientras sigue ocupado. */
    static void motivoDeOcupado(Usuario chofer, String motivo) {
        List<MovimientoAsistencia> movs = delDia(chofer, mx.sierrasurenlinea.plataforma.comun.Hora.hoy());
        MovimientoAsistencia ultimo = movs.isEmpty() ? null : movs.get(movs.size() - 1);
        if (ultimo == null || !OCUPADO.equals(ultimo.tipo)) {
            throw Errores.de(Status.CONFLICT, "Ya no estás ocupado.");
        }
        ultimo.motivo = motivo == null || motivo.isBlank() ? null : motivo.trim();
    }

    private static String accion(Usuario c, TaxiUnidad u, String tipo) {
        String unidad = u == null ? "" : " (unidad " + u.numero + ")";
        return switch (tipo) {
            case LLEGADA -> "Pasó lista a " + c.nombre + unidad;
            case FALTA -> "Marcó falta a " + c.nombre + unidad;
            case COMIDA -> c.nombre + " salió a comer";
            case PERMISO -> c.nombre + " pidió permiso";
            case OCUPADO -> c.nombre + " está ocupado con pasaje por fuera de la app";
            case REGRESO -> c.nombre + " reactivó su servicio";
            case SALIDA -> c.nombre + " terminó su turno";
            default -> tipo;
        };
    }

    private static String detalle(TaxiSitio sitio, EstadoDia antes, String tipo, String motivo, Instant ahora) {
        LocalTime hora = LocalTime.ofInstant(ahora, mx.sierrasurenlinea.plataforma.comun.Hora.ZONA);
        String h = hora.format(HORA);
        return switch (tipo) {
            case LLEGADA -> {
                long tarde = Duration.between(sitio.turnoInicio, hora).toMinutes();
                yield "Llegó a las " + h + (SIN_LISTA.equals(antes.estado()) && tarde > 0 ? " · " + tarde + " min tarde" : "")
                        + (FALTA.equals(antes.estado()) ? " · tenía falta" : "")
                        + (TERMINO.equals(antes.estado()) ? " · regresó después de terminar" : "");
            }
            case COMIDA -> "A las " + h + "; debe regresar a las "
                    + hora.plusMinutes(MINUTOS_COMIDA).format(HORA);
            case PERMISO -> "A las " + h + ": " + motivo;
            case REGRESO -> {
                long min = antes.desde() == null ? 0 : Duration.between(antes.desde(), ahora).toMinutes();
                String de = switch (antes.estado()) {
                    case COMIDA -> "la comida";
                    case OCUPADO -> "estar ocupado" + (antes.motivo() == null ? "" : ": " + antes.motivo());
                    default -> "el permiso";
                };
                yield "A las " + h + ", después de " + de + " (" + min + " min"
                        + (antes.minutosExcedidos() > 0 ? ", " + antes.minutosExcedidos() + " min de más" : "") + ")";
            }
            default -> "A las " + h + (motivo == null ? "" : ": " + motivo);
        };
    }

    private static String porQueNo(Usuario c, EstadoDia e, String tipo, boolean esBase) {
        if ((LLEGADA.equals(tipo) || FALTA.equals(tipo)) && !esBase) {
            return "La lista la pasa la base.";
        }
        if (COMIDA.equals(tipo) && e.comidaUsada()) {
            return c.nombre + " ya tomó su hora de comida hoy.";
        }
        return switch (e.estado()) {
            case SIN_LISTA -> "A " + c.nombre + " todavía no le pasan lista hoy.";
            case FALTA -> c.nombre + " tiene falta hoy.";
            case COMIDA -> c.nombre + " está en su hora de comida; primero reactiva su servicio.";
            case PERMISO -> c.nombre + " está de permiso; primero reactiva su servicio.";
            case OCUPADO -> c.nombre + " está ocupado; primero hay que marcarlo libre.";
            case TERMINO -> c.nombre + " ya terminó su turno.";
            default -> c.nombre + " ya está en servicio.";
        };
    }
}
