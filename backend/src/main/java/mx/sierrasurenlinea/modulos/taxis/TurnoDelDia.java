package mx.sierrasurenlinea.modulos.taxis;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.ChoferBreve;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.EdicionTurno;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.FilaLista;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.Resumen;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.TaxiMapa;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.UnidadDto;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.UnidadHoy;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.comun.Hora;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * El día de un sitio de taxis: turno, «chofer del día» de cada unidad, pase de lista y mapa de la
 * base. Corre dentro de la transacción de quien llama.
 */
@ApplicationScoped
public class TurnoDelDia {

    static final String CHOFER_DIA = "CHOFER_DIA";
    static final String TURNO = "TURNO";

    @Inject
    Flota flota;

    @Inject
    Event<RolDeTurnos.Revisar> rol;

    // ------------------------------------------------------------------ Resumen y turno

    public Resumen resumen(Negocio n, Usuario u) {
        TaxiSitio t = TaxiSitio.de(n);
        List<UnidadHoy> hoy = unidadesHoy(n);
        LocalTime ahora = LocalTime.now(Hora.ZONA);
        boolean enTurno = !ahora.isBefore(t.turnoInicio) && ahora.isBefore(t.turnoFin);
        return new Resumen(n.slug, n.nombre, n.colorPrimario, t.turnoInicio.toString(), t.turnoFin.toString(), Hora.hoy(),
                enTurno, u.esDueno() || Rol.ENCARGADO.equals(u.rol),
                TaxiUnidad.count("negocio = ?1 and activa = true", n),
                Usuario.count("negocio = ?1 and rol = ?2 and activo = true", n, Rol.CHOFER),
                hoy.stream().filter(UnidadHoy::confirmado).count(), hoy, t.mapaPasajero,
                t.rolTurnos, t.rolSegundos, TaxiDtos.Nocturno.de(t), t.invitados, t.rutaBase, t.veRuta(u));
    }

    /** El turno lo cambian el administrador y el presidente; la base no. */
    public Resumen cambiarTurno(Negocio n, EdicionTurno e, Usuario u) {
        if (Rol.BASE.equals(u.rol)) {
            throw Errores.de(Status.FORBIDDEN, "El turno lo cambia el presidente del sitio.");
        }
        LocalTime inicio, fin;
        try {
            inicio = LocalTime.parse(e.inicio());
            fin = LocalTime.parse(e.fin());
        } catch (Exception ex) {
            throw Errores.de(Status.BAD_REQUEST, "Escribe las horas como 06:00 y 22:00.");
        }
        if (!fin.isAfter(inicio)) {
            throw Errores.de(Status.BAD_REQUEST, "El turno debe terminar después de empezar.");
        }
        TaxiSitio t = TaxiSitio.de(n);
        String antes = t.turnoInicio + "–" + t.turnoFin;
        t.turnoInicio = inicio;
        t.turnoFin = fin;
        t.actualizado = Instant.now();
        Bitacora.anotar(u, n, TURNO, n.id, "Cambió el turno del sitio", antes + " → " + inicio + "–" + fin);
        return resumen(n, u);
    }

    /** El recargo nocturno lo cambian el administrador y el presidente; la base no. Los viajes ya pedidos no cambian. */
    public Resumen cambiarNocturno(Negocio n, TaxiDtos.EdicionNocturno e, Usuario u) {
        if (Rol.BASE.equals(u.rol)) {
            throw Errores.de(Status.FORBIDDEN, "El recargo nocturno lo cambia el presidente del sitio.");
        }
        LocalTime inicio, fin;
        try {
            inicio = LocalTime.parse(e.inicio());
            fin = LocalTime.parse(e.fin());
        } catch (Exception ex) {
            throw Errores.de(Status.BAD_REQUEST, "Escribe las horas como 22:00 y 06:00.");
        }
        if (inicio.equals(fin)) {
            throw Errores.de(Status.BAD_REQUEST, "El recargo debe empezar y terminar a horas distintas.");
        }
        TaxiSitio t = TaxiSitio.de(n);
        String antes = nocturno(t);
        t.nocturnoMonto = e.monto().setScale(2, RoundingMode.HALF_UP);
        t.nocturnoInicio = inicio;
        t.nocturnoFin = fin;
        if (!antes.equals(nocturno(t))) {
            t.actualizado = Instant.now();
            Bitacora.anotar(u, n, TURNO, n.id, "Cambió el recargo nocturno", antes + " → " + nocturno(t));
        }
        return resumen(n, u);
    }

    private static String nocturno(TaxiSitio t) {
        return (t.nocturnoMonto.signum() == 0 ? "sin recargo"
                : "$" + t.nocturnoMonto.stripTrailingZeros().toPlainString()) + ", " + t.nocturnoInicio + "–" + t.nocturnoFin;
    }

    /**
     * Si los taxis libres del sitio aparecen en el mapa del pasajero (en ubicación aproximada). Solo lo
     * cambia el administrador de la plataforma.
     */
    public Resumen mapaPasajero(Negocio n, boolean activo, Usuario u) {
        if (!u.esDueno()) {
            throw Errores.de(Status.FORBIDDEN, "El mapa de taxis para pasajeros solo lo activa el administrador.");
        }
        TaxiSitio t = TaxiSitio.de(n);
        if (t.mapaPasajero != activo) {
            t.mapaPasajero = activo;
            t.actualizado = Instant.now();
            Bitacora.anotar(u, n, "NEGOCIO", n.id,
                    activo ? "Activó el mapa de taxis libres para pasajeros" : "Apagó el mapa de taxis libres para pasajeros",
                    activo ? "Apagado → Activo" : "Activo → Apagado");
        }
        return resumen(n, u);
    }

    /** Pedir sin cuenta: lo deciden el administrador y el presidente; la base no. */
    public Resumen invitados(Negocio n, boolean activo, Usuario u) {
        if (Rol.BASE.equals(u.rol)) {
            throw Errores.de(Status.FORBIDDEN, "Pedir sin cuenta lo activa el presidente del sitio.");
        }
        TaxiSitio t = TaxiSitio.de(n);
        if (t.invitados != activo) {
            t.invitados = activo;
            t.actualizado = Instant.now();
            Bitacora.anotar(u, n, "NEGOCIO", n.id, activo ? "Activó pedir taxi sin cuenta" : "Apagó pedir taxi sin cuenta",
                    activo ? "Apagado → Activo" : "Activo → Apagado");
        }
        return resumen(n, u);
    }

    /** Que la base también vea la ruta de los viajes: lo deciden el administrador y el presidente. */
    public Resumen rutaBase(Negocio n, boolean activo, Usuario u) {
        if (Rol.BASE.equals(u.rol)) {
            throw Errores.de(Status.FORBIDDEN, "Quién ve la ruta de los viajes lo decide el presidente del sitio.");
        }
        TaxiSitio t = TaxiSitio.de(n);
        if (t.rutaBase != activo) {
            t.rutaBase = activo;
            t.actualizado = Instant.now();
            Bitacora.anotar(u, n, "NEGOCIO", n.id,
                    activo ? "Dejó que la base vea la ruta de los viajes" : "Quitó a la base la ruta de los viajes",
                    activo ? "Apagado → Activo" : "Activo → Apagado");
        }
        return resumen(n, u);
    }

    // ------------------------------------------------------------------ Chofer del día

    /** Asigna (o quita, con choferId null) quién maneja la unidad hoy. */
    public List<UnidadHoy> asignar(Negocio n, Long unidadId, Long choferId, Usuario quien) {
        TaxiUnidad unidad = flota.unidad(n, unidadId);
        LocalDate hoy = Hora.hoy();
        ChoferDia actual = ChoferDia.findById(new ChoferDia.Llave(unidad.id, hoy));
        String antes = actual == null ? "nadie" : actual.chofer.nombre;
        rol.fire(new RolDeTurnos.Revisar(n.id));
        if (choferId == null) {
            if (actual != null) {
                actual.delete();
                Bitacora.anotar(quien, n, CHOFER_DIA, unidad.id, "Dejó sin chofer la " + unidad.etiqueta() + " hoy",
                        antes + " → nadie");
            }
            return unidadesHoy(n);
        }
        asignarHoy(n, unidad, flota.chofer(n, choferId), quien);
        return unidadesHoy(n);
    }

    /** Pone al chofer en la unidad hoy (si no estaba ya) y lo anota en el historial. */
    void asignarHoy(Negocio n, TaxiUnidad unidad, Usuario chofer, Usuario quien) {
        LocalDate hoy = Hora.hoy();
        ChoferDia actual = ChoferDia.findById(new ChoferDia.Llave(unidad.id, hoy));
        String antes = actual == null ? "nadie" : actual.chofer.nombre;
        if (!unidad.activa) {
            throw Errores.de(Status.CONFLICT, "La " + unidad.etiqueta() + " está fuera de servicio.");
        }
        if (!chofer.activo) {
            throw Errores.de(Status.CONFLICT, chofer.nombre + " no tiene acceso; actívalo primero.");
        }
        ChoferDia otra = ChoferDia.<ChoferDia>find("chofer = ?1 and llave.fecha = ?2", chofer, hoy).firstResultOptional()
                .orElse(null);
        if (otra != null && !otra.unidad.id.equals(unidad.id)) {
            throw Errores.de(Status.CONFLICT, chofer.nombre + " ya maneja hoy la unidad " + otra.unidad.numero
                    + ". Quítalo de esa unidad primero.");
        }
        if (actual == null) {
            actual = new ChoferDia();
            actual.llave = new ChoferDia.Llave(unidad.id, hoy);
            actual.unidad = unidad;
        } else if (actual.chofer.id.equals(chofer.id)) {
            return;
        }
        actual.chofer = chofer;
        actual.asignadoPor = quien;
        actual.actualizado = Instant.now();
        actual.persist();
        boolean titular = unidad.titular != null && unidad.titular.id.equals(chofer.id);
        Bitacora.anotar(quien, n, CHOFER_DIA, unidad.id,
                "Hoy la " + unidad.etiqueta() + " la maneja " + chofer.nombre,
                antes + " → " + chofer.nombre + (titular ? " (titular)"
                        : unidad.titular == null ? "" : " (suplente de " + unidad.titular.nombre + ")"));
    }

    /** Cada unidad en servicio hoy con su chofer confirmado o, si no hay, el titular sugerido. */
    public List<UnidadHoy> unidadesHoy(Negocio n) {
        LocalDate hoy = Hora.hoy();
        Map<Long, ChoferDia> asignadas = ChoferDia.<ChoferDia>list("unidad.negocio = ?1 and llave.fecha = ?2", n, hoy)
                .stream().collect(Collectors.toMap(c -> c.unidad.id, Function.identity()));
        return TaxiUnidad.<TaxiUnidad>list("negocio = ?1 and activa = true", n).stream()
                .sorted(Flota::porNumero)
                .map(u -> {
                    ChoferDia c = asignadas.get(u.id);
                    if (c != null) {
                        return new UnidadHoy(UnidadDto.de(u), ChoferBreve.de(c.chofer), true,
                                c.asignadoPor == null ? null : c.asignadoPor.nombre, c.actualizado);
                    }
                    // El titular se sugiere si no maneja ya otra unidad hoy.
                    Usuario sugerido = u.titular != null && u.titular.activo
                            && asignadas.values().stream().noneMatch(d -> d.chofer.id.equals(u.titular.id))
                            ? u.titular : null;
                    return new UnidadHoy(UnidadDto.de(u), ChoferBreve.de(sugerido), false, null, null);
                })
                .toList();
    }

    // ------------------------------------------------------------------ Pase de lista

    /**
     * Pase de lista de hoy: cada unidad en servicio con su chofer (confirmado o el titular sugerido) y,
     * al final, los choferes que se movieron hoy pero ya no tienen unidad (p. ej. faltó y lo cubrieron).
     */
    public List<FilaLista> lista(Negocio n) {
        Instant ahora = Instant.now();
        Map<Long, List<MovimientoAsistencia>> movs = Asistencia.delDia(n, Hora.hoy());
        Map<Long, String> enViaje = enViaje(n);
        List<FilaLista> filas = new ArrayList<>();
        Set<Long> vistos = new HashSet<>();
        for (UnidadHoy h : unidadesHoy(n)) {
            Asistencia.EstadoDia dia = h.chofer() == null ? null : Asistencia.estado(movs.get(h.chofer().id()), ahora);
            if (h.chofer() != null) vistos.add(h.chofer().id());
            filas.add(new FilaLista(h.unidad(), h.chofer(), h.confirmado(), dia,
                    dia == null ? List.of() : Asistencia.permitidos(dia, true),
                    h.chofer() == null ? null : enViaje.get(h.chofer().id())));
        }
        movs.forEach((choferId, lista) -> {
            if (vistos.add(choferId)) {
                Asistencia.EstadoDia dia = Asistencia.estado(lista, ahora);
                filas.add(new FilaLista(null, ChoferBreve.de(lista.get(0).chofer), false, dia,
                        Asistencia.permitidos(dia, true).stream().filter(t -> !Asistencia.LLEGADA.equals(t)).toList(),
                        enViaje.get(choferId)));
            }
        });
        return filas;
    }

    /**
     * La base registra un movimiento del chofer. Al pasarle lista a un titular sugerido, queda
     * confirmado como chofer del día de su unidad.
     */
    public List<FilaLista> marcar(Negocio n, Long choferId, String tipoMovimiento, String motivo, Usuario quien) {
        Usuario chofer = flota.chofer(n, choferId);
        String tipo = tipoMovimiento.trim().toUpperCase();
        LocalDate hoy = Hora.hoy();
        TaxiUnidad unidad = ChoferDia.<ChoferDia>find("chofer = ?1 and llave.fecha = ?2", chofer, hoy)
                .firstResultOptional().map(d -> d.unidad).orElse(null);
        if (unidad == null && (Asistencia.LLEGADA.equals(tipo) || Asistencia.FALTA.equals(tipo))) {
            TaxiUnidad suya = TaxiUnidad.<TaxiUnidad>find("negocio = ?1 and titular = ?2 and activa = true", n, chofer)
                    .firstResultOptional()
                    .filter(u -> ChoferDia.findById(new ChoferDia.Llave(u.id, hoy)) == null)
                    .orElse(null);
            if (suya == null && Asistencia.LLEGADA.equals(tipo)) {
                throw Errores.de(Status.CONFLICT, chofer.nombre + " no tiene unidad hoy. Asígnale una en «Chofer del día».");
            }
            unidad = suya;
            if (Asistencia.LLEGADA.equals(tipo)) {
                asignarHoy(n, unidad, chofer, quien);
            }
        }
        Asistencia.registrar(n, TaxiSitio.de(n), chofer, unidad, tipo, motivo, quien, true);
        rol.fire(new RolDeTurnos.Revisar(n.id));
        return lista(n);
    }

    // ------------------------------------------------------------------ Mapa de la base

    public List<TaxiMapa> mapa(Negocio n) {
        Instant ahora = Instant.now();
        LocalDate hoy = Hora.hoy();
        Map<Long, List<MovimientoAsistencia>> movs = Asistencia.delDia(n, hoy);
        Map<Long, String> unidades = ChoferDia.<ChoferDia>list("unidad.negocio = ?1 and llave.fecha = ?2", n, hoy).stream()
                .collect(Collectors.toMap(d -> d.chofer.id, d -> d.unidad.numero, (a, b) -> a));
        Map<Long, String> enViaje = enViaje(n);
        return UbicacionChofer.<UbicacionChofer>list("negocio = ?1 and actualizado > ?2", n, ahora.minus(UbicacionChofer.EN_MAPA))
                .stream().map(u -> {
                    Usuario c = Usuario.findById(u.choferId);
                    return new TaxiMapa(ChoferBreve.de(c), unidades.get(c.id), Asistencia.estado(movs.get(c.id), ahora).estado(),
                            enViaje.get(c.id), u.lat, u.lng, u.rumbo, u.actualizado, u.vigente(ahora));
                }).toList();
    }

    /** id del chofer → folio del viaje que trae ahora. */
    private static Map<Long, String> enViaje(Negocio n) {
        return Viaje.<Viaje>list("negocio = ?1 and estado in ?2", n, Viaje.CON_CHOFER).stream()
                .collect(Collectors.toMap(v -> v.chofer.id, v -> v.pedido.folio, (a, b) -> a));
    }
}
