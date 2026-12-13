package mx.sierrasurenlinea.modulos.agenda;

import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Horarios libres y apartado de citas. Todo en hora de Miahuatlán. Una cita de N servicios
 * ocupa N bloques seguidos con la misma persona.
 */
public final class Agenda {

    public static final ZoneId ZONA = mx.sierrasurenlinea.plataforma.comun.Hora.ZONA;
    /** Hasta cuántos días adelante se puede apartar. */
    public static final int DIAS_ADELANTE = 30;
    /** Lo más larga que puede ser una cita, en minutos (un set de pestañas o un microblading caben). */
    public static final int MAX_MINUTOS = 360;
    private static final Locale ES = Locale.forLanguageTag("es-MX");

    private Agenda() {
    }

    public static LocalDateTime ahora() {
        return mx.sierrasurenlinea.plataforma.comun.Hora.ahora();
    }

    /** ¿Otro cliente apartó la misma hora al mismo tiempo? (la llave única de cita_bloque lo detuvo) */
    public static boolean esChoque(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof org.hibernate.exception.ConstraintViolationException
                    || (t.getMessage() != null && t.getMessage().toLowerCase().contains("uk_cita_bloque"))) {
                return true;
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return false;
    }

    /** Un horario de inicio y quiénes pueden atender a esa hora (para toda la duración). */
    public record Horario(String hora, List<Long> libres) {
    }

    /** {@code aviso}: por qué está cerrado ese día (p. ej. «Día de Muertos»), si lo cerró el encargado. */
    public record Dia(String fecha, String nombre, boolean abierto, List<Horario> horarios, String aviso) {
    }

    /**
     * Horarios en los que cabe una cita de {@code bloques} servicios, día por día.
     *
     * @param soloEmpleado si no es null, solo cuenta a esa persona
     */
    public static List<Dia> disponibilidad(Negocio n, LocalDate desde, int dias, int bloques, Long soloEmpleado) {
        AgendaConfig cfg = AgendaConfig.de(n);
        HorarioCitas horario = cfg.horario();
        int minutos = cfg.minutosCita;
        List<Usuario> profesionales = Usuario.profesionalesDe(n).stream()
                .filter(u -> soloEmpleado == null || u.id.equals(soloEmpleado)).toList();
        LocalDate hoy = ahora().toLocalDate();
        LocalDate inicio = desde.isBefore(hoy) ? hoy : desde;
        LocalDate fin = inicio.plusDays(Math.max(1, Math.min(dias, 14)));
        LocalDate tope = hoy.plusDays(DIAS_ADELANTE);
        Set<String> ocupados = ocupados(n, inicio.atStartOfDay(), fin.atStartOfDay());
        List<AgendaBloqueo> bloqueos = AgendaBloqueo.entre(n, inicio.atStartOfDay(), fin.atStartOfDay());
        long dur = (long) minutos * bloques;

        List<Dia> r = new ArrayList<>();
        for (LocalDate f = inicio; f.isBefore(fin); f = f.plusDays(1)) {
            HorarioCitas.Turno t = horario.turno(f.getDayOfWeek());
            String nombre = nombreDia(f);
            if (t == null || f.isAfter(tope)) {
                r.add(new Dia(f.toString(), nombre, false, List.of(), null));
                continue;
            }
            LocalDateTime abre = f.atTime(t.abre());
            LocalDateTime cierra = f.atTime(t.cierra());
            AgendaBloqueo cierre = bloqueos.stream()
                    .filter(b -> b.deTodos() && !b.inicio.isAfter(abre) && !b.fin.isBefore(cierra)).findFirst().orElse(null);
            if (cierre != null) {
                r.add(new Dia(f.toString(), nombre, false, List.of(),
                        cierre.motivo == null || cierre.motivo.isBlank() ? "Sin servicio" : cierre.motivo));
                continue;
            }
            List<Horario> horarios = new ArrayList<>();
            for (LocalDateTime s : inicios(minutos, f, t, bloques)) {
                List<Long> libres = profesionales.stream()
                        .filter(u -> libre(ocupados, u.id, s, bloques, minutos))
                        .filter(u -> sinBloqueo(bloqueos, u.id, s, s.plusMinutes(dur))).map(u -> u.id).toList();
                if (!libres.isEmpty()) {
                    horarios.add(new Horario(s.toLocalTime().toString(), libres));
                }
            }
            r.add(new Dia(f.toString(), nombre, true, horarios, null));
        }
        return r;
    }

    /** Inicios posibles del día: alineados al tamaño del servicio, que quepan antes del cierre y aún no pasen. */
    static List<LocalDateTime> inicios(int minutos, LocalDate f, HorarioCitas.Turno t, int bloques) {
        List<LocalDateTime> r = new ArrayList<>();
        LocalDateTime ahora = ahora();
        for (LocalTime h = t.abre(); !h.plusMinutes((long) minutos * bloques).isAfter(t.cierra())
                && h.isAfter(t.abre().minusMinutes(1)); h = h.plusMinutes(minutos)) {
            LocalDateTime s = f.atTime(h);
            if (s.isAfter(ahora)) {
                r.add(s);
            }
            if (h.plusMinutes(minutos).isBefore(h)) {
                break; // pasó de medianoche
            }
        }
        return r;
    }

    private static boolean libre(Set<String> ocupados, Long empleado, LocalDateTime s, int bloques, int minutos) {
        for (int i = 0; i < bloques; i++) {
            if (ocupados.contains(empleado + "@" + s.plusMinutes((long) minutos * i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean sinBloqueo(List<AgendaBloqueo> bloqueos, Long empleado, LocalDateTime desde, LocalDateTime hasta) {
        return bloqueos.stream().noneMatch(b -> b.cubre(empleado, desde, hasta));
    }

    private static Set<String> ocupados(Negocio n, LocalDateTime desde, LocalDateTime hasta) {
        Set<String> r = new HashSet<>();
        for (CitaBloque b : CitaBloque.<CitaBloque>list(
                "pedido.negocio = ?1 and inicio >= ?2 and inicio < ?3", n, desde, hasta)) {
            r.add(b.empleado.id + "@" + b.inicio);
        }
        return r;
    }

    /**
     * Aparta la cita del pedido (ya guardado): elige a la persona si no se dijo, revisa que la
     * hora siga libre y guarda un bloque por servicio. Si otro cliente la ganó al mismo tiempo,
     * la llave única lo detiene al guardar.
     */
    public static void apartar(Pedido p, LocalDate fecha, LocalTime hora, Long empleadoId, int bloques) {
        Negocio n = p.negocio;
        AgendaConfig cfg = AgendaConfig.de(n);
        int minutos = cfg.minutosCita;
        HorarioCitas.Turno t = cfg.horario().turno(fecha.getDayOfWeek());
        LocalDateTime s = fecha.atTime(hora);
        if (t == null || !inicios(minutos, fecha, t, bloques).contains(s)
                || fecha.isAfter(ahora().toLocalDate().plusDays(DIAS_ADELANTE))) {
            throw Errores.de(Status.CONFLICT, "Ese horario ya no está disponible. Elige otro.");
        }
        LocalDateTime termina = s.plusMinutes((long) minutos * bloques);
        Set<String> ocupados = ocupados(n, s, termina);
        List<AgendaBloqueo> sinServicio = AgendaBloqueo.entre(n, s, termina);
        List<Usuario> disponibles = Usuario.profesionalesDe(n).stream()
                .filter(u -> empleadoId == null || u.id.equals(empleadoId))
                .filter(u -> sinBloqueo(sinServicio, u.id, s, termina)).toList();
        if (disponibles.isEmpty()) {
            throw Errores.de(Status.CONFLICT, "Ese horario ya no está disponible. Elige otro.");
        }
        List<Usuario> candidatos = disponibles.stream()
                .filter(u -> libre(ocupados, u.id, s, bloques, minutos)).toList();
        if (candidatos.isEmpty()) {
            throw Errores.de(Status.CONFLICT, "Ese horario se acaba de ocupar. Elige otro.");
        }
        Usuario quien = candidatos.size() == 1 ? candidatos.get(0) : menosOcupado(n, candidatos, fecha);
        for (int i = 0; i < bloques; i++) {
            CitaBloque b = new CitaBloque();
            b.pedido = p;
            b.empleado = quien;
            b.inicio = s.plusMinutes((long) minutos * i);
            b.persist();
        }
        p.empleado = quien;
        p.citaInicio = s;
        p.citaFin = s.plusMinutes((long) minutos * bloques);
        p.cuando = texto(p.citaInicio, p.citaFin) + " con " + quien.nombre;
    }

    /** Si cualquiera puede, a quien tiene menos citas ese día. */
    private static Usuario menosOcupado(Negocio n, List<Usuario> candidatos, LocalDate fecha) {
        Map<Long, Long> carga = new HashMap<>();
        for (CitaBloque b : CitaBloque.<CitaBloque>list("pedido.negocio = ?1 and inicio >= ?2 and inicio < ?3",
                n, fecha.atStartOfDay(), fecha.plusDays(1).atStartOfDay())) {
            carga.merge(b.empleado.id, 1L, Long::sum);
        }
        return candidatos.stream().min(Comparator.comparing((Usuario u) -> carga.getOrDefault(u.id, 0L))
                .thenComparing(u -> u.id)).orElseThrow();
    }

    /** Cuántos bloques caben en la cita más larga, según lo que dura cada bloque del negocio. */
    public static int maxBloques(int minutosPorBloque) {
        return Math.max(1, MAX_MINUTOS / Math.max(1, minutosPorBloque));
    }

    /** Bloques que ocupa una cita con estos servicios: la suma de los de cada uno (al menos 1, hasta 6 h). */
    public static int bloquesDe(List<mx.sierrasurenlinea.plataforma.ordenes.PedidoLinea> lineas, int minutosPorBloque) {
        int total = lineas.stream().mapToInt(l -> l.producto == null ? 1 : Math.max(1, l.producto.bloquesCita)).sum();
        return Math.max(1, Math.min(total, maxBloques(minutosPorBloque)));
    }

    /** Libera las horas (al cancelar). */
    public static void liberar(Pedido p) {
        CitaBloque.delete("pedido", p);
    }

    /** «Lunes 18 de noviembre, 11:00 a 13:00». */
    public static String texto(LocalDateTime inicio, LocalDateTime fin) {
        String dia = inicio.getDayOfWeek().getDisplayName(TextStyle.FULL, ES);
        return Character.toUpperCase(dia.charAt(0)) + dia.substring(1) + " "
                + inicio.format(DateTimeFormatter.ofPattern("d 'de' MMMM, HH:mm", ES)) + " a "
                + fin.format(DateTimeFormatter.ofPattern("HH:mm", ES));
    }

    /** «Jueves 24 de diciembre, todo el día», «24 al 26 de diciembre» o «Viernes 20 de noviembre, 15:00 a 19:00». */
    public static String textoRango(LocalDateTime inicio, LocalDateTime fin) {
        boolean diasCompletos = inicio.toLocalTime().equals(LocalTime.MIDNIGHT) && fin.toLocalTime().equals(LocalTime.MIDNIGHT);
        if (!diasCompletos) {
            return inicio.toLocalDate().equals(fin.toLocalDate()) ? texto(inicio, fin)
                    : texto(inicio, inicio).replaceAll(" a \\d\\d:\\d\\d$", "") + " a "
                            + fin.format(DateTimeFormatter.ofPattern("d 'de' MMMM, HH:mm", ES));
        }
        LocalDate a = inicio.toLocalDate();
        LocalDate b = fin.toLocalDate().minusDays(1);
        if (a.equals(b)) {
            String dia = a.getDayOfWeek().getDisplayName(TextStyle.FULL, ES);
            return Character.toUpperCase(dia.charAt(0)) + dia.substring(1) + " "
                    + a.format(DateTimeFormatter.ofPattern("d 'de' MMMM", ES)) + ", todo el día";
        }
        return a.format(DateTimeFormatter.ofPattern(a.getMonth() == b.getMonth() ? "d" : "d 'de' MMMM", ES)) + " al "
                + b.format(DateTimeFormatter.ofPattern("d 'de' MMMM", ES));
    }

    static String nombreDia(LocalDate f) {
        LocalDate hoy = ahora().toLocalDate();
        if (f.equals(hoy)) {
            return "Hoy";
        }
        if (f.equals(hoy.plusDays(1))) {
            return "Mañana";
        }
        String dia = f.getDayOfWeek().getDisplayName(TextStyle.SHORT, ES).replace(".", "");
        return Character.toUpperCase(dia.charAt(0)) + dia.substring(1) + " " + f.getDayOfMonth();
    }
}
