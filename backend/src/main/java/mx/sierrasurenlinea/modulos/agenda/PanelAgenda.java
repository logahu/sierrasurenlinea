package mx.sierrasurenlinea.modulos.agenda;

import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.catalogo.model.Producto;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.AgendaDto;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.CambioRetoque;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.RetoqueDto;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.BloqueoDto;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.CambioHorario;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.CitaDto;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.Configuracion;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.EdicionConfiguracion;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.NuevoBloqueo;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.Profesional;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.ResultadoBloqueo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Categoria;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;
import mx.sierrasurenlinea.plataforma.ordenes.PedidoLinea;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * La agenda en el panel: citas del rango (todas o solo las del empleado), días y horas sin servicio,
 * reprogramar una cita y el horario de citas del negocio. Todo cambio queda en la bitácora. Corre
 * dentro de la transacción de quien llama.
 */
@ApplicationScoped
public class PanelAgenda {

    /** Un rango de fecha y hora [inicio, fin). */
    public record Rango(LocalDateTime inicio, LocalDateTime fin) {
    }

    /** Citas desde {@code desde} durante {@code dias} días (sin las canceladas). */
    public AgendaDto citas(Negocio n, Usuario u, String desde, int dias) {
        LocalDate inicio = fecha(desde, Agenda.ahora().toLocalDate());
        LocalDateTime de = inicio.atStartOfDay();
        LocalDateTime a = inicio.plusDays(Math.max(1, Math.min(dias, 31))).atStartOfDay();
        boolean soloMias = Rol.EMPLEADO.equals(u.rol);
        String q = "select p from Pedido p left join fetch p.empleado where p.negocio = ?1 and p.citaInicio >= ?2"
                + " and p.citaInicio < ?3 and p.estado <> 'CANCELADO'" + (soloMias ? " and p.empleado = ?4" : "")
                + " order by p.citaInicio";
        List<Pedido> pedidos = soloMias ? Pedido.<Pedido>find(q, n, de, a, u).list() : Pedido.<Pedido>find(q, n, de, a).list();
        List<AgendaBloqueo> bloqueos = AgendaBloqueo.entre(n, de, a).stream()
                .filter(b -> !soloMias || b.deTodos() || b.empleado.id.equals(u.id)).toList();
        List<CitaDto> citas = citasDto(pedidos, bloqueos);
        List<Profesional> profesionales = soloMias
                ? List.of(new Profesional(u.id, u.nombre, u.especialidades, u.rol, u.avatar))
                : Usuario.profesionalesDe(n).stream()
                        .map(x -> new Profesional(x.id, x.nombre, x.especialidades, x.rol, x.avatar)).toList();
        List<String> categorias = Categoria.delNegocio(n).stream().map(c -> c.nombre).toList();
        return new AgendaDto(n.slug, n.nombre, soloMias, profesionales, citas, categorias,
                AgendaConfig.de(n).horario().comoMapa(), AgendaConfig.de(n).minutosCita,
                bloqueos.stream().map(b -> dto(b, 0)).toList());
    }

    // ------------------------------------------------------------------ Horarios sin servicio

    /** Días y horas sin servicio de hoy en adelante, con cuántas citas caen en cada uno. */
    public List<BloqueoDto> bloqueos(Negocio n) {
        LocalDateTime ahora = Agenda.ahora();
        return AgendaBloqueo.<AgendaBloqueo>find("select b from AgendaBloqueo b left join fetch b.empleado"
                        + " where b.negocio = ?1 and b.fin > ?2 order by b.inicio", n, ahora).list().stream()
                .map(b -> dto(b, citasEn(n, b.inicio, b.fin, b.empleado == null ? null : b.empleado.id).size()))
                .toList();
    }

    /**
     * Bloquea días completos (fecha a fechaFin) o unas horas de un día, para todo el negocio o
     * una persona. Si ya hay citas ahí y no viene {@code confirmar}, no guarda y dice cuáles.
     */
    public ResultadoBloqueo bloquear(Negocio n, NuevoBloqueo b, Usuario quien) {
        Rango r = rangoDeBloqueo(b, Agenda.ahora());
        Usuario empleado = null;
        if (b.empleadoId() != null) {
            empleado = Usuario.profesionalesDe(n).stream().filter(x -> x.id.equals(b.empleadoId())).findFirst()
                    .orElseThrow(() -> Errores.de(Status.BAD_REQUEST, "Esa persona no atiende citas en este negocio."));
        }
        List<Pedido> afectadas = citasEn(n, r.inicio(), r.fin(), b.empleadoId());
        if (!afectadas.isEmpty() && !b.confirmar()) {
            return new ResultadoBloqueo(null, citasDto(afectadas, List.of()));
        }
        AgendaBloqueo nuevo = new AgendaBloqueo();
        nuevo.negocio = n;
        nuevo.empleado = empleado;
        nuevo.inicio = r.inicio();
        nuevo.fin = r.fin();
        nuevo.motivo = b.motivo() == null || b.motivo().isBlank() ? null : b.motivo().trim();
        nuevo.creadoPor = quien;
        nuevo.persist();
        String aQuien = empleado == null ? "todo el negocio" : empleado.nombre;
        Bitacora.anotar(quien, n, Bitacora.NEGOCIO, n.id, "Bloqueó la agenda de " + n.nombre,
                Agenda.textoRango(r.inicio(), r.fin()) + " · " + aQuien + (nuevo.motivo == null ? "" : " · " + nuevo.motivo)
                        + (afectadas.isEmpty() ? "" : " · " + afectadas.size() + " cita(s) por reprogramar"));
        return new ResultadoBloqueo(dto(nuevo, afectadas.size()), citasDto(afectadas, List.of(nuevo)));
    }

    public void quitarBloqueo(Negocio n, Long id, Usuario quien) {
        AgendaBloqueo b = AgendaBloqueo.<AgendaBloqueo>findByIdOptional(id).filter(x -> x.negocio.id.equals(n.id))
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "Ese bloqueo ya no existe."));
        Bitacora.anotar(quien, n, Bitacora.NEGOCIO, n.id, "Quitó un bloqueo de la agenda de " + n.nombre,
                Agenda.textoRango(b.inicio, b.fin) + " · " + (b.empleado == null ? "todo el negocio" : b.empleado.nombre));
        b.delete();
    }

    // ------------------------------------------------------------------ Reprogramar

    /**
     * El encargado mueve una cita a otro día, hora o persona (p. ej. si cayó en un horario sin
     * servicio). Libera las horas de antes y aparta las nuevas con la misma duración.
     */
    public CitaDto reprogramar(Long pedidoId, CambioHorario c, Usuario u) {
        Pedido p = Pedido.<Pedido>findByIdOptional(pedidoId).filter(x -> x.citaInicio != null)
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe esa cita."));
        if (!u.puedeEditar(p.negocio)) {
            throw Errores.de(Status.FORBIDDEN, "Solo el encargado puede cambiar el horario de una cita.");
        }
        if (Pedido.CANCELADO.equals(p.estado) || Pedido.ENTREGADO.equals(p.estado)) {
            throw Errores.de(Status.BAD_REQUEST, "Esa cita ya no se puede cambiar.");
        }
        LocalTime hora;
        try {
            hora = LocalTime.parse(c.hora());
        } catch (DateTimeParseException e) {
            throw Errores.de(Status.BAD_REQUEST, "Hora no válida.");
        }
        String antes = p.cuando;
        int bloques = (int) Math.max(1, CitaBloque.count("pedido", p));
        Agenda.liberar(p);
        Agenda.apartar(p, fecha(c.fecha(), Agenda.ahora().toLocalDate()), hora, c.empleadoId(), bloques);
        try {
            CitaBloque.flush();
        } catch (RuntimeException e) {
            throw Errores.de(Status.CONFLICT, "Ese horario se acaba de ocupar. Elige otro.");
        }
        Bitacora.anotar(u, p.negocio, Bitacora.PEDIDO, p.id, "Cambió el horario de la cita " + p.folio,
                antes + " → " + p.cuando);
        return citasDto(List.of(p), AgendaBloqueo.entre(p.negocio, p.citaInicio, p.citaFin)).get(0);
    }

    // ------------------------------------------------------------------ Configuración

    public Configuracion configuracion(Negocio n) {
        AgendaConfig cfg = AgendaConfig.de(n);
        return new Configuracion(n.tieneModulo(Modulo.AGENDA), cfg.minutosCita, cfg.horario().comoMapa(), cfg.recordatorios);
    }

    public Configuracion guardarConfiguracion(Negocio n, EdicionConfiguracion c, Usuario quien) {
        // Prender o apagar la agenda es del administrador (paso 7); el encargado solo cambia horario y duración.
        boolean activa = quien.esDueno() ? c.activa() : n.tieneModulo(Modulo.AGENDA);
        Map<Integer, HorarioCitas.Turno> dias = horario(c.horario(), activa);
        AgendaConfig cfg = AgendaConfig.de(n);
        String antes = n.tieneModulo(Modulo.AGENDA) + " · " + cfg.minutosCita + " min · " + cfg.horarioCitas
                + (cfg.recordatorios ? " · con recordatorios" : "");
        n.cambiarModulo(Modulo.AGENDA, activa);
        cfg.minutosCita = c.minutosCita();
        cfg.horarioCitas = HorarioCitas.json(dias);
        if (c.recordatorios() != null) {
            cfg.recordatorios = c.recordatorios();
        }
        if (!cfg.isPersistent()) {
            cfg.persist();
        }
        Bitacora.anotar(quien, n, Bitacora.NEGOCIO, n.id, "Cambió la agenda de citas de " + n.nombre,
                antes + " → " + n.tieneModulo(Modulo.AGENDA) + " · " + cfg.minutosCita + " min · " + cfg.horarioCitas
                        + (cfg.recordatorios ? " · con recordatorios" : ""));
        return configuracion(n);
    }

    // ------------------------------------------------------------------ Aviso de retoque

    /** Los servicios del negocio con sus días de retoque. */
    public List<RetoqueDto> retoques(Negocio n) {
        Map<Long, Integer> dias = RetoqueDeServicio.<RetoqueDeServicio>listAll().stream()
                .collect(Collectors.toMap(r -> r.productoId, r -> r.dias));
        return Producto.<Producto>list(
                        "categoria.negocio = ?1 order by categoria.orden, nombre", n).stream()
                .map(p -> new RetoqueDto(p.id, p.nombre, p.categoria.nombre, dias.get(p.id))).toList();
    }

    /** Fija (o quita, con null) cada cuántos días se invita a volver por ese servicio. */
    public RetoqueDto cambiarRetoque(Negocio n, Long productoId, CambioRetoque c, Usuario quien) {
        var p = Producto.<Producto>findByIdOptional(productoId)
                .filter(x -> x.categoria.negocio.id.equals(n.id))
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe ese servicio."));
        RetoqueDeServicio r = RetoqueDeServicio.findById(p.id);
        String antes = r == null ? "sin aviso" : r.dias + " días";
        if (c.dias() == null) {
            if (r != null) {
                r.delete();
            }
        } else {
            if (r == null) {
                r = new RetoqueDeServicio();
                r.productoId = p.id;
                r.dias = c.dias();
                r.persist();
            } else {
                r.dias = c.dias();
            }
        }
        Bitacora.anotar(quien, n, Bitacora.NEGOCIO, n.id, "Cambió el aviso de retoque de " + p.nombre,
                antes + " → " + (c.dias() == null ? "sin aviso" : c.dias() + " días"));
        return new RetoqueDto(p.id, p.nombre, p.categoria.nombre, c.dias());
    }

    // ------------------------------------------------------------------ Consultas

    private static List<CitaDto> citasDto(List<Pedido> pedidos, List<AgendaBloqueo> bloqueos) {
        Map<Long, List<PedidoLinea>> lineas = pedidos.isEmpty() ? Map.of()
                : PedidoLinea.<PedidoLinea>find("select l from PedidoLinea l left join fetch l.producto pr"
                                + " left join fetch pr.categoria where l.pedido in ?1 order by l.orden", pedidos).list().stream()
                        .collect(Collectors.groupingBy(l -> l.pedido.id));
        Map<Long, String> respuestas = pedidos.isEmpty() ? Map.of()
                : RecordatorioCita.<RecordatorioCita>list("pedidoId in ?1 and respuesta is not null",
                                pedidos.stream().map(p -> p.id).toList()).stream()
                        .collect(Collectors.toMap(r -> r.pedidoId, r -> r.respuesta));
        return pedidos.stream().map(p -> {
            List<PedidoLinea> ls = lineas.getOrDefault(p.id, List.of());
            String categoria = ls.stream().filter(l -> l.producto != null && l.producto.categoria != null)
                    .map(l -> l.producto.categoria.nombre).findFirst().orElse(null);
            return new CitaDto(p.id, p.folio, p.estado, p.citaInicio, p.citaFin,
                    p.empleado == null ? null : p.empleado.id, p.empleado == null ? null : p.empleado.nombre,
                    p.clienteNombre, p.clienteTelefono, ls.stream().map(l -> l.nombre).toList(), p.notas, p.prueba,
                    categoria, p.empleado != null && bloqueos.stream()
                            .anyMatch(b -> b.cubre(p.empleado.id, p.citaInicio, p.citaFin)),
                    respuestas.get(p.id));
        }).toList();
    }

    private static BloqueoDto dto(AgendaBloqueo b, int afectadas) {
        return new BloqueoDto(b.id, b.inicio, b.fin, b.empleado == null ? null : b.empleado.id,
                b.empleado == null ? null : b.empleado.nombre, b.motivo, afectadas);
    }

    /** Citas vigentes (no canceladas) que se cruzan con el rango y la persona (null = todas). */
    private static List<Pedido> citasEn(Negocio n, LocalDateTime inicio, LocalDateTime fin, Long empleadoId) {
        return Pedido.<Pedido>find("select p from Pedido p left join fetch p.empleado where p.negocio = ?1"
                        + " and p.citaInicio < ?3 and p.citaFin > ?2 and p.estado <> 'CANCELADO' order by p.citaInicio",
                n, inicio, fin).list().stream()
                .filter(p -> empleadoId == null || (p.empleado != null && p.empleado.id.equals(empleadoId))).toList();
    }

    // ------------------------------------------------------------------ Reglas (sin base de datos)

    /** La fecha pedida (2026-12-24) o, si viene vacía, {@code hoy}. */
    static LocalDate fecha(String texto, LocalDate hoy) {
        try {
            return texto == null || texto.isBlank() ? hoy : LocalDate.parse(texto);
        } catch (DateTimeParseException e) {
            throw Errores.de(Status.BAD_REQUEST, "Fecha no válida.");
        }
    }

    /**
     * El rango que cubre un bloqueo: unas horas de un día o días completos. Lo que ya pasó se recorta
     * a {@code ahora}; no puede estar todo en el pasado ni ir más de un año adelante.
     */
    static Rango rangoDeBloqueo(NuevoBloqueo b, LocalDateTime ahora) {
        LocalDate dia = fecha(b.fecha(), ahora.toLocalDate());
        LocalDateTime inicio;
        LocalDateTime fin;
        boolean conHoras = b.horaInicio() != null && !b.horaInicio().isBlank();
        try {
            if (conHoras) {
                inicio = dia.atTime(LocalTime.parse(b.horaInicio()));
                fin = dia.atTime(LocalTime.parse(b.horaFin() == null ? "" : b.horaFin()));
            } else {
                LocalDate ultimo = b.fechaFin() == null || b.fechaFin().isBlank() ? dia : LocalDate.parse(b.fechaFin());
                inicio = dia.atStartOfDay();
                fin = ultimo.plusDays(1).atStartOfDay();
            }
        } catch (DateTimeParseException e) {
            throw Errores.de(Status.BAD_REQUEST, "Revisa las fechas y horas (formato 10:00).");
        }
        if (!fin.isAfter(inicio)) {
            throw Errores.de(Status.BAD_REQUEST, conHoras ? "La hora final debe ser después de la inicial."
                    : "El último día no puede ser antes del primero.");
        }
        if (!fin.isAfter(ahora)) {
            throw Errores.de(Status.BAD_REQUEST, "Ese horario ya pasó.");
        }
        if (inicio.isBefore(ahora)) {
            inicio = ahora.withSecond(0).withNano(0);
        }
        if (fin.isAfter(ahora.plusDays(366))) {
            throw Errores.de(Status.BAD_REQUEST, "Solo se puede bloquear hasta un año adelante.");
        }
        return new Rango(inicio, fin);
    }

    /** El horario semanal capturado (1 = lunes … 7 = domingo; vacío = cerrado), validado. */
    static Map<Integer, HorarioCitas.Turno> horario(Map<Integer, List<String>> horario, boolean activa) {
        Map<Integer, HorarioCitas.Turno> dias = new HashMap<>();
        for (Map.Entry<Integer, List<String>> e : horario.entrySet()) {
            if (e.getKey() == null || e.getKey() < 1 || e.getKey() > 7) {
                throw Errores.de(Status.BAD_REQUEST, "Día no válido.");
            }
            List<String> v = e.getValue();
            if (v == null || v.isEmpty()) {
                continue;
            }
            try {
                HorarioCitas.Turno t = new HorarioCitas.Turno(LocalTime.parse(v.get(0)), LocalTime.parse(v.get(1)));
                if (!t.abre().isBefore(t.cierra())) {
                    throw Errores.de(Status.BAD_REQUEST, "La hora de cierre debe ser después de la de apertura.");
                }
                dias.put(e.getKey(), t);
            } catch (DateTimeParseException | IndexOutOfBoundsException ex) {
                throw Errores.de(Status.BAD_REQUEST, "Revisa las horas del horario (formato 10:00).");
            }
        }
        if (activa && dias.isEmpty()) {
            throw Errores.de(Status.BAD_REQUEST, "Para activar la agenda abre al menos un día.");
        }
        return dias;
    }
}
