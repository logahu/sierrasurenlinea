package mx.sierrasurenlinea.modulos.taxis;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.comun.Hora;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Tablero del presidente del sitio: cómo va el sitio en un periodo (hoy, 7 o 30 días), con los viajes que
 * se pidieron en ese periodo. No cuenta los programados que todavía no llegan, ni los de prueba salvo que
 * se pidan ({@code pruebas}: mientras el sitio está en pruebas, casi todos lo son).
 * Lo ven el presidente y el administrador; la base no.
 */
@ApplicationScoped
public class TableroSitio {

    static final List<Integer> PERIODOS = List.of(1, 7, 30);
    /** Colonias que se muestran en «de dónde piden» y «a dónde van». */
    static final int TOP_COLONIAS = 5;

    public record Tablero(String sitio, int dias, LocalDate desde, LocalDate hasta, boolean conPruebas, long deprueba,
                          Totales totales,
                          List<Cuenta> porHora, List<Cuenta> porDia, List<PorChofer> choferes,
                          List<Cuenta> origenes, List<Cuenta> destinos, Calidad calidad) {
    }

    /**
     * {@code esperaMin}: de que pide a que un chofer lo toma; {@code llegadaMin}: de que lo toma a que llega
     * al punto de recogida. Promedios en minutos con un decimal (null sin datos).
     */
    public record Totales(long pedidos, long terminados, long cancelados, long canceladosPasajero,
                          long canceladosChofer, long canceladosBase, BigDecimal cobrado, BigDecimal ticketPromedio,
                          Double esperaMin, Double llegadaMin, long sinCuenta, long programados, long alertasSos) {
    }

    /** Una barra: etiqueta (hora «07», fecha «2026-12-28» o colonia) y cuántos. */
    public record Cuenta(String clave, long viajes) {
    }

    public record PorChofer(Long id, String nombre, long viajes, BigDecimal cobrado, Double estrellas, long calificaciones) {
    }

    /** Calificación del periodo y quejas sin resolver del sitio (de cualquier fecha). */
    public record Calidad(Double estrellas, long calificaciones, long quejasAbiertas) {
    }

    public Tablero de(Negocio n, int dias, boolean pruebas, Usuario u) {
        if (Rol.BASE.equals(u.rol)) {
            throw Errores.de(Status.FORBIDDEN, "El tablero del sitio lo ve el presidente.");
        }
        if (!PERIODOS.contains(dias)) {
            throw Errores.de(Status.BAD_REQUEST, "Elige hoy, 7 o 30 días.");
        }
        LocalDate hasta = Hora.hoy();
        LocalDate desde = hasta.minusDays(dias - 1L);
        Instant inicio = desde.atStartOfDay(Hora.ZONA).toInstant();
        List<Viaje> todos = Viaje.<Viaje>list("negocio = ?1 and creado >= ?2 and estado <> ?3", n, inicio, Viaje.PROGRAMADO);
        long deprueba = todos.stream().filter(v -> v.pedido.prueba).count();
        List<Viaje> viajes = pruebas ? todos : todos.stream().filter(v -> !v.pedido.prueba).toList();
        List<Viaje> terminados = viajes.stream().filter(v -> Viaje.TERMINADO.equals(v.estado)).toList();
        List<Viaje> cancelados = viajes.stream().filter(v -> Viaje.CANCELADO.equals(v.estado)).toList();

        BigDecimal cobrado = terminados.stream().map(v -> v.cobrado).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long conCobro = terminados.stream().filter(v -> v.cobrado != null).count();
        BigDecimal ticket = conCobro == 0 ? null
                : cobrado.divide(BigDecimal.valueOf(conCobro), 0, java.math.RoundingMode.HALF_UP);
        // La espera de los programados no cuenta: se asignan solos 20 min antes de su hora.
        Double espera = promedioMin(viajes.stream().filter(v -> v.programadoPara == null)
                .map(v -> minutos(v.creado, v.asignado)).toList());
        Double llegada = promedioMin(viajes.stream().map(v -> minutos(v.asignado, v.llego)).toList());

        Totales tot = new Totales(viajes.size(), terminados.size(), cancelados.size(),
                cuantos(cancelados, MensajeViaje.PASAJERO), cuantos(cancelados, MensajeViaje.CHOFER),
                cuantos(cancelados, MensajeViaje.BASE), cobrado, ticket, espera, llegada,
                viajes.stream().filter(v -> v.invitado).count(),
                viajes.stream().filter(v -> v.programadoPara != null).count(),
                viajes.isEmpty() ? 0 : AlertaSos.count("viaje in ?1", viajes));

        // Por hora del día (0 a 23) y por día del periodo.
        Map<String, Long> horas = new LinkedHashMap<>();
        for (int h = 0; h < 24; h++) horas.put(String.format("%02d", h), 0L);
        Map<String, Long> diasMap = new LinkedHashMap<>();
        for (LocalDate d = desde; !d.isAfter(hasta); d = d.plusDays(1)) diasMap.put(d.toString(), 0L);
        for (Viaje v : viajes) {
            ZonedDateTime t = v.creado.atZone(Hora.ZONA);
            horas.merge(String.format("%02d", t.getHour()), 1L, Long::sum);
            diasMap.merge(t.toLocalDate().toString(), 1L, Long::sum);
        }

        // Calificaciones de los viajes del periodo.
        List<CalificacionViaje> califs = viajes.isEmpty() ? List.of()
                : CalificacionViaje.<CalificacionViaje>list("viaje in ?1", viajes);
        Map<Long, List<CalificacionViaje>> califPorChofer = califs.stream().filter(c -> c.chofer != null)
                .collect(Collectors.groupingBy(c -> c.chofer.id));

        Map<Long, List<Viaje>> porChofer = terminados.stream().filter(v -> v.chofer != null)
                .collect(Collectors.groupingBy(v -> v.chofer.id));
        Map<Long, Usuario> choferes = new HashMap<>();
        terminados.stream().filter(v -> v.chofer != null).forEach(v -> choferes.putIfAbsent(v.chofer.id, v.chofer));
        List<PorChofer> filas = new ArrayList<>();
        for (Map.Entry<Long, List<Viaje>> e : porChofer.entrySet()) {
            List<CalificacionViaje> cs = califPorChofer.getOrDefault(e.getKey(), List.of());
            filas.add(new PorChofer(e.getKey(), choferes.get(e.getKey()).nombre, e.getValue().size(),
                    e.getValue().stream().map(v -> v.cobrado).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add),
                    promedio(cs), cs.size()));
        }
        filas.sort(Comparator.comparingLong(PorChofer::viajes).reversed().thenComparing(PorChofer::nombre));

        long quejas = QuejaTaxi.count("negocio = ?1 and estado in ?2 and prueba = false", n,
                List.of(QuejaTaxi.NUEVA, QuejaTaxi.EN_REVISION));
        Calidad calidad = new Calidad(promedio(califs), califs.size(), quejas);

        return new Tablero(n.nombre, dias, desde, hasta, pruebas, deprueba, tot, cuentas(horas), cuentas(diasMap), filas,
                top(viajes, v -> v.origenColonia), top(viajes, v -> v.destinoColonia), calidad);
    }

    private static long cuantos(List<Viaje> cancelados, String quien) {
        return cancelados.stream().filter(v -> quien.equals(v.canceladoPor)).count();
    }

    private static Double minutos(Instant a, Instant b) {
        return a == null || b == null || b.isBefore(a) ? null : Duration.between(a, b).toSeconds() / 60.0;
    }

    private static Double promedioMin(List<Double> xs) {
        List<Double> v = xs.stream().filter(Objects::nonNull).toList();
        return v.isEmpty() ? null : Math.round(v.stream().mapToDouble(Double::doubleValue).average().orElse(0) * 10) / 10.0;
    }

    private static Double promedio(List<CalificacionViaje> cs) {
        return cs.isEmpty() ? null : Math.round(cs.stream().mapToInt(c -> c.estrellas).average().orElse(0) * 10) / 10.0;
    }

    private static List<Cuenta> cuentas(Map<String, Long> m) {
        return m.entrySet().stream().map(e -> new Cuenta(e.getKey(), e.getValue())).toList();
    }

    private static List<Cuenta> top(List<Viaje> viajes, Function<Viaje, String> colonia) {
        return viajes.stream().map(colonia).filter(Objects::nonNull)
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(TOP_COLONIAS).map(e -> new Cuenta(e.getKey(), e.getValue())).toList();
    }
}
