package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Lo que ve el chofer al entrar: su sitio, el turno, la unidad que maneja hoy y su estado del día.
 * Desde aquí sale a comer, pide permiso, reactiva su servicio o termina su turno.
 */
@Path("/api/chofer")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed(Rol.CHOFER)
public class ChoferResource {

    @Inject
    SesionActual sesion;

    @Inject
    jakarta.enterprise.event.Event<RolDeTurnos.Revisar> revisiones;

    public record MiTurno(String sitio, String sitioSlug, String color, String turnoInicio, String turnoFin,
                          boolean enTurno, LocalDate hoy, TaxiDtos.UnidadDto unidad, boolean esTitular,
                          String asignadoPor, String licencia, LocalDate licenciaVence, boolean licenciaVencida,
                          String nombre, String avatar, Asistencia.EstadoDia dia, List<String> acciones,
                          int minutosComida, Instant proximoProgramado, boolean ubicacionPorApp,
                          Opiniones.Promedio calificacion) {
    }

    /** Si tiene un viaje apartado de aquí a este tiempo, se le advierte al marcarse ocupado. */
    private static final java.time.Duration PROGRAMADO_PRONTO = java.time.Duration.ofMinutes(60);

    @GET
    @Path("/hoy")
    @Transactional
    public MiTurno hoy() {
        return miTurno(sesion.usuario());
    }

    /** El chofer registra su comida, un permiso (con motivo), su regreso o el fin de su turno. */
    @POST
    @Path("/estado")
    @Transactional
    public MiTurno estado(@Valid @NotNull TaxiDtos.MovimientoNuevo m) {
        Usuario u = sesion.usuario();
        ChoferDia dia = delDia(u);
        Asistencia.registrar(u.negocio, TaxiSitio.de(u.negocio), u, dia == null ? null : dia.unidad,
                m.tipo().trim().toUpperCase(), m.motivo(), u, false);
        revisiones.fire(new RolDeTurnos.Revisar(u.negocio.id));
        return miTurno(u);
    }

    /** Cómo le salió el servicio por el que está ocupado (opcional). */
    @jakarta.ws.rs.PUT
    @Path("/ocupado")
    @Transactional
    public MiTurno motivoDeOcupado(@Valid @NotNull Viajes.Motivo m) {
        Usuario u = sesion.usuario();
        Asistencia.motivoDeOcupado(u, m.motivo());
        return miTurno(u);
    }

    // ------------------------------------------------------------------ Ubicación en vivo

    /** Lo que manda el celular: grados, precisión en metros, rumbo en grados y velocidad en m/s. */
    public record MiUbicacion(@NotNull Double lat, @NotNull Double lng, Double precision, Double rumbo, Double velocidad) {
    }

    /**
     * El celular del chofer manda dónde va (cada ~10 s). Solo se acepta en servicio u ocupado; se guarda la
     * última y, si va en un viaje, se anota en su recorrido ({@link RutaDelViaje}). Devuelve 204.
     */
    @POST
    @Path("/ubicacion")
    @Transactional
    public jakarta.ws.rs.core.Response ubicacion(@Valid @NotNull MiUbicacion m) {
        Usuario u = sesion.usuario();
        mx.sierrasurenlinea.plataforma.comun.Ubicacion p = mx.sierrasurenlinea.plataforma.comun.Ubicacion.de(m.lat(), m.lng());
        if (p == null) {
            throw Errores.de(jakarta.ws.rs.core.Response.Status.BAD_REQUEST, "Ubicación fuera de rango.");
        }
        Asistencia.EstadoDia dia = Asistencia.estado(Asistencia.delDia(u, mx.sierrasurenlinea.plataforma.comun.Hora.hoy()), Instant.now());
        if (!Asistencia.EN_SERVICIO.equals(dia.estado()) && !Asistencia.OCUPADO.equals(dia.estado()) && Viaje.enCursoDe(u).isEmpty()) {
            UbicacionChofer.borrar(u.id);
            throw Errores.de(jakarta.ws.rs.core.Response.Status.CONFLICT, "Tu ubicación solo se comparte mientras estás en servicio.");
        }
        UbicacionChofer x = UbicacionChofer.findById(u.id);
        boolean app = sesion.esDeLaApp();
        if (!app && x != null && x.laMandaLaApp(Instant.now())) {
            return jakarta.ws.rs.core.Response.noContent().build();
        }
        if (x == null) {
            x = new UbicacionChofer();
            x.choferId = u.id;
            x.negocio = u.negocio;
        }
        x.desdeApp = app;
        x.lat = p.lat();
        x.lng = p.lng();
        x.precision = m.precision() == null ? null : (int) Math.min(99_999, Math.round(m.precision()));
        x.rumbo = m.rumbo() == null || m.rumbo().isNaN() ? null : (int) Math.round(m.rumbo()) % 360;
        x.velocidad = m.velocidad() == null || m.velocidad().isNaN() || m.velocidad() < 0 ? null
                : java.math.BigDecimal.valueOf(Math.min(9999, m.velocidad())).setScale(2, java.math.RoundingMode.HALF_UP);
        x.actualizado = Instant.now();
        x.persist();
        // En viaje, también se anota en su recorrido.
        Integer precision = x.precision;
        Instant cuando = x.actualizado;
        Viaje.enCursoDe(u).ifPresent(v -> RutaDelViaje.anotar(v, p, precision, cuando));
        return jakarta.ws.rs.core.Response.noContent().build();
    }

    /** Dejar de compartir: el taxi desaparece del mapa. */
    @jakarta.ws.rs.DELETE
    @Path("/ubicacion")
    @Transactional
    public jakarta.ws.rs.core.Response dejarDeCompartir() {
        Usuario u = sesion.usuario();
        UbicacionChofer x = UbicacionChofer.findById(u.id);
        // Cada quien apaga lo suyo: el navegador no quita la que manda la app.
        if (x != null && (sesion.esDeLaApp() || !x.laMandaLaApp(Instant.now()))) {
            UbicacionChofer.borrar(u.id);
        }
        return jakarta.ws.rs.core.Response.noContent().build();
    }

    // ------------------------------------------------------------------ Viajes

    /** Mi viaje en curso y, si estoy en servicio y libre, los viajes que esperan chofer. */
    public record MisViajes(Viajes.ViajeDto enCurso, List<Viajes.ViajeDto> disponibles, boolean puedeTomar,
                            List<Viajes.ViajeDto> programados, TaxiDtos.MiRol rol, Sos.MiAlerta sos) {
    }

    public record Avance(@NotNull String estado, java.math.BigDecimal cobrado) {
    }

    @Inject
    Viajes viajes;

    @Inject
    RolDeTurnos rol;

    @GET
    @Path("/viajes")
    public MisViajes viajes() {
        Long sitio = sesion.alEntrar(() -> sesion.usuario().negocio.id);
        rol.alDia(sitio, Instant.now());
        return QuarkusTransaction.requiringNew().call(() -> {
            viajes.procesarProgramados(Instant.now());
            return misViajes(sesion.usuario());
        });
    }

    @POST
    @Path("/viajes/{id}/tomar")
    @Transactional
    public MisViajes tomar(@PathParam("id") Long id) {
        Usuario u = sesion.usuario();
        viajes.asignar(delSitio(u, id), u, u);
        return misViajes(u);
    }

    /** Rol de turnos: no quiere el viaje que le toca; pasa al final y se le ofrece al que sigue. */
    @POST
    @Path("/viajes/{id}/rechazar")
    @Transactional
    public MisViajes rechazar(@PathParam("id") Long id) {
        Usuario u = sesion.usuario();
        rol.rechazar(u, id);
        return misViajes(u);
    }

    @POST
    @Path("/viajes/{id}/estado")
    @Transactional
    public MisViajes avanzar(@PathParam("id") Long id, @Valid @NotNull Avance a) {
        Usuario u = sesion.usuario();
        viajes.avanzar(delSitio(u, id), u, a.estado().trim().toUpperCase(), a.cobrado());
        return misViajes(u);
    }

    @POST
    @Path("/viajes/{id}/soltar")
    @Transactional
    public MisViajes soltar(@PathParam("id") Long id, Viajes.Motivo m) {
        Usuario u = sesion.usuario();
        viajes.soltar(delSitio(u, id), u, m == null ? null : m.motivo());
        return misViajes(u);
    }

    @Inject
    Sos sos;

    /** SOS del chofer: avisa a la base y al presidente; el pasajero no se entera. */
    @POST
    @Path("/viajes/{id}/sos")
    @Transactional
    public MisViajes sos(@PathParam("id") Long id, Sos.Activacion a) {
        Usuario u = sesion.usuario();
        sos.activar(suyo(u, id), MensajeViaje.CHOFER, a, u, null);
        return misViajes(u);
    }

    /** Fue un error o ya está bien. */
    @POST
    @Path("/viajes/{id}/sos/cancelar")
    @Transactional
    public MisViajes cancelarSos(@PathParam("id") Long id) {
        Usuario u = sesion.usuario();
        sos.cancelar(suyo(u, id), MensajeViaje.CHOFER, u, null);
        return misViajes(u);
    }

    /** Un viaje del sitio que lleva este chofer. */
    private static Viaje suyo(Usuario u, Long id) {
        Viaje v = delSitio(u, id);
        if (v.chofer == null || !v.chofer.id.equals(u.id)) {
            throw Errores.de(jakarta.ws.rs.core.Response.Status.NOT_FOUND, "Ese viaje no es tuyo.");
        }
        return v;
    }

    @POST
    @Path("/viajes/{id}/cancelar")
    @Transactional
    public MisViajes cancelar(@PathParam("id") Long id, Viajes.Motivo m) {
        Usuario u = sesion.usuario();
        Viaje v = delSitio(u, id);
        if (v.chofer == null || !v.chofer.id.equals(u.id)) {
            throw Errores.de(jakarta.ws.rs.core.Response.Status.NOT_FOUND, "Ese viaje no es tuyo.");
        }
        viajes.cancelar(v, MensajeViaje.CHOFER, m == null ? null : m.motivo(), u, null);
        return misViajes(u);
    }

    @POST
    @Path("/viajes/{id}/mensajes")
    @Transactional
    public MisViajes mensaje(@PathParam("id") Long id, @Valid @NotNull Viajes.Texto t) {
        Usuario u = sesion.usuario();
        Viaje v = delSitio(u, id);
        if (v.chofer == null || !v.chofer.id.equals(u.id)) {
            throw Errores.de(jakarta.ws.rs.core.Response.Status.NOT_FOUND, "Ese viaje no es tuyo.");
        }
        viajes.mensaje(v, MensajeViaje.CHOFER, t.texto());
        return misViajes(u);
    }

    private static Viaje delSitio(Usuario u, Long id) {
        Viaje v = Viajes.paraCambiar(id);
        if (!v.negocio.id.equals(u.negocio.id)) {
            throw Errores.de(jakarta.ws.rs.core.Response.Status.NOT_FOUND, "No existe ese viaje.");
        }
        return v;
    }

    private static MisViajes misViajes(Usuario u) {
        TaxiDtos.MiRol rol = RolDeTurnos.mio(u);
        Viaje enCurso = Viaje.enCursoDe(u).orElse(null);
        Asistencia.EstadoDia dia = Asistencia.estado(Asistencia.delDia(u, mx.sierrasurenlinea.plataforma.comun.Hora.hoy()), Instant.now());
        boolean puede = enCurso == null && Asistencia.EN_SERVICIO.equals(dia.estado())
                && ChoferDia.count("chofer = ?1 and llave.fecha = ?2", u, mx.sierrasurenlinea.plataforma.comun.Hora.hoy()) > 0;
        List<Viajes.ViajeDto> disponibles = puede
                ? Viaje.<Viaje>list("negocio = ?1 and estado = ?2 order by creado", u.negocio, Viaje.SOLICITADO)
                        .stream().filter(v -> !rol.activo() || v.rolAbierto || v.ofrecidoA(u))
                        .map(v -> Viajes.dto(v, false)).toList()
                : List.of();
        List<Viajes.ViajeDto> programados = Viaje.<Viaje>list("chofer = ?1 and estado = ?2 order by programadoPara",
                u, Viaje.PROGRAMADO).stream().map(v -> Viajes.dto(v, false)).toList();
        return new MisViajes(enCurso == null ? null : Viajes.dto(enCurso, false), disponibles, puede, programados, rol,
                enCurso == null ? null : Sos.mia(enCurso, MensajeViaje.CHOFER));
    }

    private static ChoferDia delDia(Usuario u) {
        return ChoferDia.<ChoferDia>find("chofer = ?1 and llave.fecha = ?2", u, mx.sierrasurenlinea.plataforma.comun.Hora.hoy())
                .firstResultOptional().orElse(null);
    }

    private static MiTurno miTurno(Usuario u) {
        Negocio n = u.negocio;
        TaxiSitio t = TaxiSitio.de(n);
        LocalDate hoy = mx.sierrasurenlinea.plataforma.comun.Hora.hoy();
        LocalTime ahora = LocalTime.now(mx.sierrasurenlinea.plataforma.comun.Hora.ZONA);
        ChoferDia dia = delDia(u);
        TaxiChofer f = TaxiChofer.<TaxiChofer>findByIdOptional(u.id).orElse(null);
        LocalDate vence = f == null ? null : f.licenciaVence;
        Asistencia.EstadoDia estado = Asistencia.estado(Asistencia.delDia(u, hoy), Instant.now());
        return new MiTurno(n.nombre, n.slug, n.colorPrimario, t.turnoInicio.toString(), t.turnoFin.toString(),
                !ahora.isBefore(t.turnoInicio) && ahora.isBefore(t.turnoFin), hoy,
                dia == null ? null : TaxiDtos.UnidadDto.de(dia.unidad),
                dia != null && dia.unidad.titular != null && dia.unidad.titular.id.equals(u.id),
                dia == null || dia.asignadoPor == null ? null : dia.asignadoPor.nombre,
                f == null ? null : f.licencia, vence, vence != null && vence.isBefore(hoy),
                u.nombre, u.avatar, estado,
                // Con un viaje en curso no sale a comer, ni pide permiso, ni termina su turno.
                Viaje.enCursoDe(u).isPresent() ? List.of() : Asistencia.permitidos(estado, false),
                Asistencia.MINUTOS_COMIDA,
                Viaje.<Viaje>find("chofer = ?1 and estado = ?2 and programadoPara <= ?3 order by programadoPara", u,
                        Viaje.PROGRAMADO, Instant.now().plus(PROGRAMADO_PRONTO)).firstResultOptional()
                        .map(v -> v.programadoPara).orElse(null),
                UbicacionChofer.<UbicacionChofer>findByIdOptional(u.id).filter(x -> x.laMandaLaApp(Instant.now())).isPresent(),
                Opiniones.delChofer(u));
    }
}
