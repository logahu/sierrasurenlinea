package mx.sierrasurenlinea.modulos.taxis;

import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.comun.Hora;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.catalogo.model.Producto;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.colonias.Colonia;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.ordenes.EstadoCambiado;
import mx.sierrasurenlinea.plataforma.avisos.Notificador;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;
import mx.sierrasurenlinea.plataforma.ordenes.PedidoCambioDeEstado;
import mx.sierrasurenlinea.plataforma.comun.Ubicacion;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Reglas de los viajes en taxi.
 *
 * <pre>
 *   SOLICITADO ──la base asigna / el chofer lo toma──▶ ASIGNADO ──llegué──▶ LLEGO ──subió──▶ A_BORDO ──▶ TERMINADO
 *        ▲                                                │                      │
 *        └────────────── el chofer lo suelta ─────────────┴──────────────────────┘
 *   Cancelan: el pasajero (antes de subir), la base (cuando sea) o el chofer (llegó y no salió el pasajero).
 * </pre>
 *
 * Cada viaje es también un {@link Pedido} (modo TAXI): su estado se mantiene al día para que el cliente
 * lo vea en «Mis pedidos», reciba avisos push y sume al programa de lealtad al terminar.
 */
@ApplicationScoped
public class Viajes {

    public static final String MODO = Pedido.MODO_TAXI;
    static final String ENTIDAD = "VIAJE";

    @Inject
    jakarta.enterprise.event.Event<PedidoCambioDeEstado> cambios;

    @Inject
    Notificador notificador;

    @Inject
    Event<EstadoCambiado> estadoCambiado;

    @Inject
    Event<Aviso> avisos;

    @Inject
    RolDeTurnos rolDeTurnos;

    // ------------------------------------------------------------------ DTO

    public record Solicitud(
            @NotBlank(message = "Escribe dónde te recogemos.") @Size(max = 100) String origen,
            @Size(max = 160, message = "La referencia es muy larga.") String origenReferencia,
            Double lat, Double lng,
            @NotBlank(message = "Escribe a dónde vas.") @Size(max = 100) String destino,
            @Size(max = 160, message = "La referencia es muy larga.") String destinoReferencia,
            Double destinoLat, Double destinoLng,
            @Min(value = 1, message = "Al menos 1 pasajero.") @Max(value = 6, message = "Máximo 6 pasajeros.") Integer pasajeros,
            @Size(max = 300, message = "La nota es muy larga.") String notas,
            /** Para una hora (null = ahora): de 30 min a 7 días, dentro del turno del sitio. */
            Instant programadoPara) {
    }

    /** Anticipación mínima y máxima de un viaje programado; cuándo se activa y se recuerda. */
    static final java.time.Duration ANTICIPACION_MIN = java.time.Duration.ofMinutes(30);
    static final java.time.Duration ANTICIPACION_MAX = java.time.Duration.ofDays(7);
    static final java.time.Duration ACTIVAR_ANTES = java.time.Duration.ofMinutes(20);
    static final java.time.Duration RECORDAR_ANTES = java.time.Duration.ofMinutes(60);
    static final java.time.Duration CANCELAR_SIN_PROBLEMA = java.time.Duration.ofMinutes(15);
    /** Un chofer no puede tener reservados dos viajes con menos de esto entre uno y otro. */
    static final java.time.Duration SEPARACION_RESERVAS = java.time.Duration.ofMinutes(45);
    static final int MAX_PROGRAMADOS = 3;

    private static final java.time.format.DateTimeFormatter CUANDO =
            java.time.format.DateTimeFormatter.ofPattern("EEE d 'de' MMM, HH:mm", new java.util.Locale("es", "MX"));

    /** «mar 2 de dic, 05:30» en la hora de Miahuatlán. */
    static String cuando(Instant i) {
        return CUANDO.format(i.atZone(mx.sierrasurenlinea.plataforma.comun.Hora.ZONA));
    }

    public record Texto(@NotBlank(message = "Escribe el mensaje.") @Size(max = 300, message = "Máximo 300 letras.") String texto) {
    }

    public record Motivo(@Size(max = 200, message = "Máximo 200 letras.") String motivo) {
    }

    public record MensajeDto(Long id, String de, String texto, Instant creado) {
    }

    public record PasajeroDto(String nombre, String telefono) {
    }

    /** Dónde va el taxi ahora (si su celular comparte la ubicación y es reciente). */
    public record TaxiEnMapa(BigDecimal lat, BigDecimal lng, Integer rumbo, Instant actualizado) {
    }

    /**
     * {@code calificacion}: la que puso este pasajero; {@code promedioChofer}: null con menos de 3.
     * Las dos solo van para el pasajero.
     * {@code etaMinutos}/{@code distanciaKm}: del taxi al punto de recogida (asignado) o al destino
     * (a bordo, si se marcó en el mapa); aproximados, sin servicio de rutas.
     */
    public record ViajeDto(Long id, String folio, String sitioSlug, String sitio, String color, String telefonoBase,
                           String estado, String origen, String origenReferencia, BigDecimal origenLat,
                           BigDecimal origenLng, String destino, String destinoReferencia, BigDecimal destinoLat,
                           BigDecimal destinoLng, TaxiEnMapa taxi, Integer etaMinutos, Double distanciaKm,
                           int pasajeros, String notas,
                           BigDecimal estimado, BigDecimal cobrado, TaxiDtos.ChoferBreve chofer,
                           TaxiDtos.UnidadDto unidad, PasajeroDto pasajero, String asignadoPor,
                           Instant creado, Instant asignado, Instant llego, Instant aBordo, Instant terminado,
                           Instant cancelado, String canceladoPor, String motivoCancelacion, boolean prueba,
                           List<MensajeDto> mensajes, Instant programadoPara, boolean cancelacionTardia,
                           Oferta oferta, BigDecimal recargo, boolean invitado,
                           Integer calificacion, Opiniones.Promedio promedioChofer, Sos.MiAlerta sos) {
    }

    /**
     * Rol de turnos, mientras espera chofer (el pasajero no lo ve): a quién se le ofrece y cuánto le queda,
     * o {@code abierto} si nadie de la fila lo tomó.
     */
    public record Oferta(TaxiDtos.ChoferBreve chofer, Integer restan, boolean abierto) {
    }

    /** Aviso push a un usuario del panel (chofer) o a un cliente, después de guardar. */
    public record Aviso(Long usuarioId, Long clienteId, String titulo, String cuerpo, String etiqueta, String url) {
    }

    /**
     * El viaje como lo ve cada quien. El pasajero no ve el teléfono del chofer (le escribe por
     * mensajes o llama a la base).
     */
    public static ViajeDto dto(Viaje v, boolean paraPasajero) {
        Pedido p = v.pedido;
        TaxiDtos.ChoferBreve chofer = TaxiDtos.ChoferBreve.de(v.chofer);
        if (paraPasajero && chofer != null) {
            chofer = new TaxiDtos.ChoferBreve(chofer.id(), chofer.nombre(), null, chofer.avatar());
        }
        List<MensajeDto> mensajes = MensajeViaje.<MensajeViaje>list("viaje = ?1 order by id", v).stream()
                .map(m -> new MensajeDto(m.id, m.de, m.texto, m.creado)).toList();
        TaxiEnMapa taxi = null;
        Integer eta = null;
        Double km = null;
        if (v.chofer != null && Viaje.CON_CHOFER.contains(v.estado)) {
            UbicacionChofer u = UbicacionChofer.findById(v.chofer.id);
            if (u != null && u.vigente(Instant.now())) {
                taxi = new TaxiEnMapa(u.lat, u.lng, u.rumbo, u.actualizado);
                BigDecimal lat = Viaje.A_BORDO.equals(v.estado) ? v.destinoLat : Viaje.ASIGNADO.equals(v.estado) ? v.origenLat : null;
                BigDecimal lng = Viaje.A_BORDO.equals(v.estado) ? v.destinoLng : Viaje.ASIGNADO.equals(v.estado) ? v.origenLng : null;
                if (lat != null && lng != null) {
                    double d = Geo.km(u.lat, u.lng, lat, lng);
                    km = Geo.redondo(d);
                    eta = Geo.minutos(d);
                }
            }
        }
        return new ViajeDto(v.id, p.folio, v.negocio.slug, v.negocio.nombre, v.negocio.colorPrimario,
                v.negocio.telefono, v.estado, v.origenColonia, v.origenReferencia, v.origenLat, v.origenLng,
                v.destinoColonia, v.destinoReferencia, v.destinoLat, v.destinoLng, taxi, eta, km, v.pasajeros, v.notas, v.estimado, v.cobrado, chofer,
                v.unidad == null ? null : paraPasajero ? TaxiDtos.UnidadDto.paraPasajero(v.unidad) : TaxiDtos.UnidadDto.de(v.unidad),
                new PasajeroDto(p.clienteNombre, p.clienteTelefono),
                v.asignadoPor == null ? null : v.asignadoPor.nombre, v.creado, v.asignado, v.llego, v.aBordo,
                v.terminado, v.cancelado, v.canceladoPor, v.motivoCancelacion, p.prueba, mensajes, v.programadoPara,
                v.cancelacionTardia,
                paraPasajero || !Viaje.SOLICITADO.equals(v.estado) || (v.ofertaChofer == null && !v.rolAbierto) ? null
                        : new Oferta(TaxiDtos.ChoferBreve.de(v.ofertaChofer),
                                v.ofertaChofer == null ? null : RolDeTurnos.restan(v, Instant.now()), v.rolAbierto),
                v.recargo, v.invitado,
                paraPasajero ? Opiniones.estrellasDe(v) : null,
                paraPasajero && v.chofer != null && Viaje.CON_CHOFER.contains(v.estado) ? Opiniones.delChofer(v.chofer) : null,
                // El SOS del pasajero solo lo ve él (y la base): el chofer nunca.
                paraPasajero ? Sos.mia(v, MensajeViaje.PASAJERO) : null);
    }

    // ------------------------------------------------------------------ Pedir

    public Viaje pedir(Cliente c, Negocio n, Solicitud s) {
        if (!n.tieneModulo(Modulo.TAXIS)) {
            throw Errores.de(Status.NOT_FOUND, n.nombre + " no es un sitio de taxis.");
        }
        Instant programado = s.programadoPara();
        if (programado == null && Viaje.count("pedido.cliente = ?1 and estado in ?2", c, Viaje.ACTIVOS) > 0) {
            throw Errores.de(Status.CONFLICT, "Ya tienes un viaje en curso. Termínalo o cancélalo para pedir otro.");
        }
        if (programado != null) {
            validarHora(n, programado);
            if (Viaje.count("pedido.cliente = ?1 and estado = ?2", c, Viaje.PROGRAMADO) >= MAX_PROGRAMADOS) {
                throw Errores.de(Status.CONFLICT, "Ya tienes " + MAX_PROGRAMADOS + " viajes programados. Espera a que pase uno o cancela alguno.");
            }
        }
        return crear(new Pasajero(c, c.nombre, c.telefono, c.probador, null), n, s);
    }

    /** Quién viaja: con cuenta, o un invitado ({@code cliente} null) con la huella de su clave. */
    record Pasajero(Cliente cliente, String nombre, String telefono, boolean prueba, String invitadoHash) {
    }

    /** Guarda el viaje (ya validado) y avisa a la base y a los choferes. */
    Viaje crear(Pasajero quien, Negocio n, Solicitud s) {
        Instant programado = s.programadoPara();
        Ubicacion punto = Ubicacion.de(s.lat(), s.lng());
        String origen = limpio(s.origen());
        String destino = limpio(s.destino());
        Viaje v = new Viaje();
        v.negocio = n;
        v.invitado = quien.cliente() == null;
        v.invitadoHash = quien.invitadoHash();
        v.origenColonia = origen;
        v.origenReferencia = limpio(s.origenReferencia());
        v.destinoColonia = destino;
        v.destinoReferencia = limpio(s.destinoReferencia());
        v.pasajeros = s.pasajeros() == null ? 1 : s.pasajeros();
        v.notas = limpio(s.notas());
        // Según la hora del viaje: la programada o la de ahora.
        v.recargo = TaxiSitio.de(n).recargoA(programado == null ? Hora.ahora().toLocalTime()
                : programado.atZone(Hora.ZONA).toLocalTime());
        BigDecimal tarifa = estimado(n, destino);
        v.estimado = tarifa == null ? null : tarifa.add(v.recargo);
        if (programado != null) {
            v.estado = Viaje.PROGRAMADO;
            v.programadoPara = programado;
            // Si falta menos de una hora, la confirmación ya hace de recordatorio.
            v.recordatorio = programado.isBefore(Instant.now().plus(RECORDAR_ANTES));
        }
        if (punto != null) {
            v.origenLat = punto.lat();
            v.origenLng = punto.lng();
        }
        Ubicacion destinoPunto = Ubicacion.de(s.destinoLat(), s.destinoLng());
        if (destinoPunto != null) {
            v.destinoLat = destinoPunto.lat();
            v.destinoLng = destinoPunto.lng();
        }

        Pedido p = new Pedido();
        p.negocio = n;
        p.tipo = "Viaje en taxi";
        p.modo = MODO;
        p.cliente = quien.cliente();
        p.clienteNombre = quien.nombre();
        p.clienteTelefono = quien.telefono();
        p.prueba = quien.prueba();
        p.entregar = recortar(origen + (v.origenReferencia == null ? "" : " · " + v.origenReferencia), 300);
        p.colonia = origen;
        p.cuando = programado == null ? "Ahora" : cuando(programado);
        p.notas = v.notas;
        p.totalEstimado = v.estimado;
        p.lat = v.origenLat;
        p.lng = v.origenLng;
        p.mensaje = recortar((programado == null ? "" : "Programado para " + cuando(programado) + " · ") + "Taxi de " + origen + (v.origenReferencia == null ? "" : " (" + v.origenReferencia + ")")
                + " a " + destino + (v.destinoReferencia == null ? "" : " (" + v.destinoReferencia + ")")
                + " · " + v.pasajeros + (v.pasajeros == 1 ? " pasajero" : " pasajeros")
                + (v.notas == null ? "" : " · " + v.notas), 4000);
        p.creado = Instant.now();
        p.actualizado = p.creado;
        p.persistAndFlush();
        p.folio = Pedido.folioDe(n, p.id);
        v.pedido = p;
        v.creado = p.creado;
        v.persist();
        if (quien.cliente() == null) {
            Bitacora.delSistema(n, ENTIDAD, p.id, p.clienteNombre + " pidió sin cuenta el viaje " + p.folio, origen + " → " + destino);
        } else Bitacora.anotar(quien.cliente(), n, ENTIDAD, p.id, programado == null ? "Pidió el viaje " + p.folio
                : "Programó el viaje " + p.folio + " para " + cuando(programado), origen + " → " + destino);
        nuevo.fire(new ViajeNuevo(p.id, n.id, RolDeTurnos.activo(n)));
        return v;
    }

    @Inject
    Event<ViajeNuevo> nuevo;

    @Inject
    Event<RolDeTurnos.Revisar> rol;

    /** {@code conRol}: el sitio ofrece los viajes por turno. */
    public record ViajeNuevo(Long id, Long negocioId, boolean conRol) {
    }

    /**
     * Ya guardado: avisa a la base y a los choferes del sitio que hay un viaje nuevo. Con rol de turnos
     * a los choferes no: {@link RolDeTurnos} le avisa solo al que le toca.
     */
    void alPedir(@Observes(during = TransactionPhase.AFTER_SUCCESS) ViajeNuevo e) {
        CompletableFuture.runAsync(() -> notificador.pedidoNuevo(e.id(), !e.conRol()));
        rolDeTurnos.alCambiar(new RolDeTurnos.Revisar(e.negocioId()));
    }

    void alAvisar(@Observes(during = TransactionPhase.AFTER_SUCCESS) Aviso a) {
        CompletableFuture.runAsync(() -> notificador.aviso(a.usuarioId(), a.clienteId(), a.titulo(), a.cuerpo(),
                a.etiqueta(), a.url()));
    }

    /** Precio aproximado: la tarifa de la zona de la colonia de destino (si está en el catálogo). */
    /** La tarifa de la zona de destino, sin recargo; null si la colonia no tiene zona o el sitio no tiene esa tarifa. */
    static BigDecimal estimado(Negocio n, String destino) {
        String zona = Colonia.porNombre(destino).map(c -> c.zona).orElse(null);
        if (zona == null) {
            return null;
        }
        return Producto.<Producto>list("categoria.negocio = ?1 and lower(nombre) = ?2", n, zona.toLowerCase()).stream()
                .filter(t -> t.unidadPrecio == null || !t.unidadPrecio.startsWith("extra"))
                .map(t -> t.precio).findFirst().orElse(null);
    }

    /** De 30 min a 7 días y dentro del turno del sitio. */
    static void validarHora(Negocio n, Instant programado) {
        Instant ahora = Instant.now();
        if (programado.isBefore(ahora.plus(ANTICIPACION_MIN))) {
            throw Errores.de(Status.BAD_REQUEST, "Los viajes programados se piden con al menos 30 minutos de anticipación.");
        }
        if (programado.isAfter(ahora.plus(ANTICIPACION_MAX))) {
            throw Errores.de(Status.BAD_REQUEST, "Se pueden programar viajes hasta con 7 días de anticipación.");
        }
        TaxiSitio t = TaxiSitio.de(n);
        java.time.LocalTime hora = programado.atZone(mx.sierrasurenlinea.plataforma.comun.Hora.ZONA).toLocalTime();
        if (hora.isBefore(t.turnoInicio) || !hora.isBefore(t.turnoFin)) {
            throw Errores.de(Status.BAD_REQUEST, "El sitio da servicio de " + t.turnoInicio + " a " + t.turnoFin + ". Elige una hora en ese horario.");
        }
    }

    // ------------------------------------------------------------------ Programados

    /** La base reserva (o quita) el chofer de un viaje programado. */
    public void reservar(Viaje v, Usuario chofer, Usuario quien) {
        if (!Viaje.PROGRAMADO.equals(v.estado)) {
            throw Errores.de(Status.CONFLICT, "Solo se reserva chofer a los viajes programados.");
        }
        Usuario antes = v.chofer;
        if (chofer != null) {
            if (!chofer.activo) {
                throw Errores.de(Status.CONFLICT, chofer.nombre + " no tiene acceso.");
            }
            Viaje.<Viaje>list("chofer = ?1 and estado = ?2 and id <> ?3", chofer, Viaje.PROGRAMADO, v.id).stream()
                    .filter(o -> java.time.Duration.between(o.programadoPara, v.programadoPara).abs().compareTo(SEPARACION_RESERVAS) < 0)
                    .findFirst().ifPresent(o -> {
                        throw Errores.de(Status.CONFLICT, chofer.nombre + " ya tiene el viaje " + o.pedido.folio + " a las "
                                + cuando(o.programadoPara) + ".");
                    });
        }
        if (antes != null && chofer != null && antes.id.equals(chofer.id)) {
            return;
        }
        v.chofer = chofer;
        v.asignadoPor = chofer == null ? null : quien;
        v.pedido.actualizado = Instant.now();
        Bitacora.anotar(quien, v.negocio, ENTIDAD, v.id,
                chofer == null ? "Quitó el chofer reservado del viaje " + v.pedido.folio
                        : "Reservó el viaje " + v.pedido.folio + " a " + chofer.nombre,
                cuando(v.programadoPara) + (antes == null ? "" : " · antes: " + antes.nombre));
        if (chofer != null) {
            avisos.fire(new Aviso(chofer.id, null, "🗓️ Viaje programado " + v.pedido.folio,
                    cuando(v.programadoPara) + " · recoger en " + v.origenColonia, "reserva-" + v.id, "/admin/mi-turno"));
        }
        if (antes != null) {
            avisos.fire(new Aviso(antes.id, null, "Viaje " + v.pedido.folio + " reasignado",
                    "Ya no tienes el viaje de " + cuando(v.programadoPara) + ".", "reserva-" + v.id, "/admin/mi-turno"));
        }
    }

    /** Cada minuto: recordatorio 1 h antes y activación 20 min antes de los viajes programados. */
    @io.quarkus.scheduler.Scheduled(every = "60s", identity = "taxis-programados",
            concurrentExecution = io.quarkus.scheduler.Scheduled.ConcurrentExecution.SKIP)
    void cadaMinuto() {
        try {
            procesarProgramados(Instant.now());
        } catch (RuntimeException e) {
            org.jboss.logging.Logger.getLogger(Viajes.class).warn("Taxis: no se pudieron procesar los programados", e);
        }
    }

    /**
     * Manda los recordatorios que tocan y activa los viajes cuya hora está a 20 min o menos. También
     * se llama al consultar los viajes, por si el servidor estuvo dormido.
     */
    @jakarta.transaction.Transactional
    public void procesarProgramados(Instant ahora) {
        List<Viaje> recordar = Viaje.<Viaje>find("estado = ?1 and recordatorio = false and programadoPara <= ?2",
                Viaje.PROGRAMADO, ahora.plus(RECORDAR_ANTES)).withLock(LockModeType.PESSIMISTIC_WRITE).list();
        for (Viaje v : recordar) {
            v.recordatorio = true;
            String hora = cuando(v.programadoPara);
            if (v.pedido.cliente != null) {
                avisos.fire(new Aviso(null, v.pedido.cliente.id, "⏰ Tu taxi de " + hora,
                        "Te recogemos en " + v.origenColonia + ". " + v.negocio.nombre + " te avisa cuando vaya en camino.",
                        "recordatorio-" + v.id, "/" + v.negocio.slug));
            }
            if (v.chofer != null) {
                avisos.fire(new Aviso(v.chofer.id, null, "⏰ Viaje programado " + v.pedido.folio,
                        hora + " · recoger en " + v.origenColonia, "recordatorio-" + v.id, "/admin/mi-turno"));
            }
        }
        List<Viaje> activar = Viaje.<Viaje>find("estado = ?1 and programadoPara <= ?2", Viaje.PROGRAMADO,
                ahora.plus(ACTIVAR_ANTES)).withLock(LockModeType.PESSIMISTIC_WRITE).list();
        for (Viaje v : activar) {
            Usuario reservado = v.chofer;
            Usuario quien = v.asignadoPor;
            v.estado = Viaje.SOLICITADO;
            v.chofer = null;
            v.asignadoPor = null;
            v.pedido.actualizado = ahora;
            String folio = v.pedido.folio;
            if (reservado != null) {
                try {
                    asignar(v, reservado, quien == null ? reservado : quien, true);
                    continue;
                } catch (jakarta.ws.rs.WebApplicationException e) {
                    Bitacora.delSistema(v.negocio, ENTIDAD, v.id, "Viaje programado " + folio + ": " + reservado.nombre
                            + " no estaba disponible", "Queda libre para otro chofer");
                    avisos.fire(new Aviso(reservado.id, null, "Viaje " + folio + " pasó a otro chofer",
                            "No estabas en servicio o libre a la hora del viaje.", "reserva-" + v.id, "/admin/mi-turno"));
                }
            } else {
                Bitacora.delSistema(v.negocio, ENTIDAD, v.id, "Se activó el viaje programado " + folio,
                        cuando(v.programadoPara) + " · espera chofer");
            }
            nuevo.fire(new ViajeNuevo(v.id, v.negocio.id, RolDeTurnos.activo(v.negocio)));
        }
    }

    // ------------------------------------------------------------------ Tiempo de espera

    /** Choferes en servicio, con unidad hoy y sin viaje: los que pueden ir por alguien ya. */
    static List<Usuario> libres(Negocio n) {
        java.time.LocalDate hoy = mx.sierrasurenlinea.plataforma.comun.Hora.hoy();
        Instant ahora = Instant.now();
        java.util.Set<Long> ocupados = new java.util.HashSet<>();
        Viaje.<Viaje>list("negocio = ?1 and estado in ?2", n, Viaje.CON_CHOFER).forEach(v -> ocupados.add(v.chofer.id));
        java.util.Map<Long, List<MovimientoAsistencia>> movs = Asistencia.delDia(n, hoy);
        return ChoferDia.<ChoferDia>list("unidad.negocio = ?1 and llave.fecha = ?2", n, hoy).stream()
                .map(d -> d.chofer)
                .filter(c -> c.activo && !ocupados.contains(c.id))
                .filter(c -> Asistencia.EN_SERVICIO.equals(Asistencia.estado(movs.get(c.id), ahora).estado()))
                .toList();
    }

    public static TaxiDtos.Espera espera(Negocio n, Ubicacion punto) {
        List<Usuario> libres = libres(n);
        if (punto == null || libres.isEmpty()) {
            return new TaxiDtos.Espera(libres.size(), null, null);
        }
        Instant ahora = Instant.now();
        java.util.Set<Long> ids = new java.util.HashSet<>(libres.stream().map(c -> c.id).toList());
        return UbicacionChofer.<UbicacionChofer>list("negocio", n).stream()
                .filter(u -> ids.contains(u.choferId) && u.vigente(ahora))
                .mapToDouble(u -> Geo.km(u.lat, u.lng, punto.lat(), punto.lng()))
                .min()
                .stream().mapToObj(d -> new TaxiDtos.Espera(libres.size(), Geo.minutos(d), Geo.redondo(d)))
                .findFirst()
                .orElse(new TaxiDtos.Espera(libres.size(), null, null));
    }

    // ------------------------------------------------------------------ Asignar

    /** El viaje bloqueado para cambiarlo (dos choferes no pueden tomar el mismo). */
    static Viaje paraCambiar(Long id) {
        Viaje v = Viaje.findById(id, LockModeType.PESSIMISTIC_WRITE);
        if (v == null) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese viaje.");
        }
        return v;
    }

    /** La base asigna (o reasigna) el viaje, o el chofer lo toma ({@code quien} = el chofer). */
    public void asignar(Viaje v, Usuario chofer, Usuario quien) {
        asignar(v, chofer, quien, false);
    }

    /** {@code sistema}: lo activa el sistema con el chofer reservado (queda así en el historial). */
    void asignar(Viaje v, Usuario chofer, Usuario quien, boolean sistema) {
        boolean porBase = !quien.id.equals(chofer.id);
        boolean reasignar = porBase && (Viaje.ASIGNADO.equals(v.estado) || Viaje.LLEGO.equals(v.estado));
        if (!Viaje.SOLICITADO.equals(v.estado) && !reasignar) {
            throw Errores.de(Status.CONFLICT, Viaje.SOLICITADO.equals(v.estado) || v.chofer == null
                    ? "Ese viaje ya no se puede asignar."
                    : "Ese viaje ya lo tiene " + v.chofer.nombre + ".");
        }
        if (v.chofer != null && v.chofer.id.equals(chofer.id)) {
            return;
        }
        if (!chofer.activo) {
            throw Errores.de(Status.CONFLICT, chofer.nombre + " no tiene acceso.");
        }
        Asistencia.EstadoDia dia = Asistencia.estado(Asistencia.delDia(chofer, mx.sierrasurenlinea.plataforma.comun.Hora.hoy()), Instant.now());
        if (!Asistencia.EN_SERVICIO.equals(dia.estado())) {
            boolean ocupado = Asistencia.OCUPADO.equals(dia.estado());
            throw Errores.de(Status.CONFLICT, porBase
                    ? chofer.nombre + (ocupado ? " está ocupado con otro pasaje." : " no está en servicio ahora.")
                    : ocupado ? "Estás ocupado. Márcate libre para tomar viajes." : "Para tomar viajes tienes que estar en servicio.");
        }
        Viaje.enCursoDe(chofer).filter(otro -> !otro.id.equals(v.id)).ifPresent(otro -> {
            throw Errores.de(Status.CONFLICT, porBase
                    ? chofer.nombre + " ya trae el viaje " + otro.pedido.folio + "."
                    : "Ya traes el viaje " + otro.pedido.folio + ". Termínalo primero.");
        });
        ChoferDia hoy = ChoferDia.<ChoferDia>find("chofer = ?1 and llave.fecha = ?2", chofer, mx.sierrasurenlinea.plataforma.comun.Hora.hoy())
                .firstResultOptional()
                .orElseThrow(() -> Errores.de(Status.CONFLICT, chofer.nombre + " no tiene unidad hoy."));
        if (!porBase && !sistema) {
            RolDeTurnos.puedeTomar(v, chofer);
        }
        Usuario leTocaba = v.ofertaChofer;
        v.quitarOferta();
        v.rolAbierto = false;
        rol.fire(new RolDeTurnos.Revisar(v.negocio.id));
        if (leTocaba != null && !leTocaba.id.equals(chofer.id)) {
            avisos.fire(new Aviso(leTocaba.id, null, "Viaje " + v.pedido.folio + " asignado a otro chofer",
                    "La base se lo dio a " + chofer.nombre + ". Conservas tu lugar en el rol.", "viaje-" + v.id, "/admin/mi-turno"));
        }
        Usuario anterior = v.chofer;
        v.chofer = chofer;
        v.unidad = hoy.unidad;
        v.asignadoPor = porBase ? quien : null;
        v.asignado = Instant.now();
        v.llego = null;
        v.estado = Viaje.ASIGNADO;
        Pedido p = v.pedido;
        p.repartidor = chofer;
        String antesAsignar = p.estado;
        p.estado = Pedido.ACEPTADO;
        p.actualizado = v.asignado;
        cambios.fire(new PedidoCambioDeEstado(p, antesAsignar, p.estado));
        String unidad = "unidad " + v.unidad.numero;
        if (sistema) {
            Bitacora.delSistema(v.negocio, ENTIDAD, v.id, "Viaje programado " + p.folio + " asignado a " + chofer.nombre
                    + " (reservado)", unidad);
        } else Bitacora.anotar(quien, v.negocio, ENTIDAD, v.id, porBase
                        ? (anterior == null ? "Asignó el viaje " : "Reasignó el viaje ") + p.folio + " a " + chofer.nombre
                        : chofer.nombre + " tomó el viaje " + p.folio,
                (anterior == null ? "" : anterior.nombre + " → " + chofer.nombre + " · ") + unidad);
        estadoCambiado.fire(new EstadoCambiado(v.id));
        if (porBase) {
            avisos.fire(new Aviso(chofer.id, null, "🚕 Viaje " + p.folio,
                    "Recoge en " + v.origenColonia + (v.origenReferencia == null ? "" : " · " + v.origenReferencia),
                    "viaje-" + v.id, "/admin/mi-turno"));
        }
        if (anterior != null) {
            avisos.fire(new Aviso(anterior.id, null, "Viaje " + p.folio + " reasignado",
                    "La base se lo pasó a " + chofer.nombre + ".", "viaje-" + v.id, "/admin/mi-turno"));
        }
    }

    // ------------------------------------------------------------------ El chofer avanza

    /** Llegué, ya subió, terminé. Al terminar se registra lo cobrado y suma al programa de lealtad. */
    public void avanzar(Viaje v, Usuario chofer, String nuevo, BigDecimal cobrado) {
        if (v.chofer == null || !v.chofer.id.equals(chofer.id)) {
            throw Errores.de(Status.NOT_FOUND, "Ese viaje no es tuyo.");
        }
        boolean valido = switch (nuevo) {
            case Viaje.LLEGO -> Viaje.ASIGNADO.equals(v.estado);
            case Viaje.A_BORDO -> Viaje.ASIGNADO.equals(v.estado) || Viaje.LLEGO.equals(v.estado);
            case Viaje.TERMINADO -> Viaje.A_BORDO.equals(v.estado);
            default -> false;
        };
        if (!valido) {
            throw Errores.de(Status.CONFLICT, "No se puede pasar de " + texto(v.estado) + " a " + texto(nuevo) + ".");
        }
        Instant ahora = Instant.now();
        Pedido p = v.pedido;
        String antes = p.estado;
        String detalle = null;
        switch (nuevo) {
            case Viaje.LLEGO -> {
                v.llego = ahora;
                p.estado = Pedido.EN_CAMINO;
            }
            case Viaje.A_BORDO -> {
                v.aBordo = ahora;
                p.estado = Pedido.EN_CAMINO;
            }
            default -> {
                BigDecimal monto = cobrado != null ? cobrado : v.estimado;
                if (monto != null && (monto.signum() < 0 || monto.compareTo(BigDecimal.valueOf(5000)) > 0)) {
                    throw Errores.de(Status.BAD_REQUEST, "Revisa lo cobrado.");
                }
                v.cobrado = monto;
                v.terminado = ahora;
                p.estado = Pedido.ENTREGADO;
                if (monto != null) {
                    p.totalEstimado = monto;
                }
                detalle = monto == null ? null : "Cobró $" + monto.stripTrailingZeros().toPlainString();
            }
        }
        v.estado = nuevo;
        p.actualizado = ahora;
        Bitacora.anotar(chofer, v.negocio, ENTIDAD, v.id, "Viaje " + p.folio + ": " + texto(nuevo), detalle);
        if (Viaje.TERMINADO.equals(nuevo)) {
            rol.fire(new RolDeTurnos.Revisar(v.negocio.id));
        }
        // Al terminar (ENTREGADO), lealtad suma el viaje al programa del sitio.
        cambios.fire(new PedidoCambioDeEstado(p, antes, p.estado));
        if (!Viaje.A_BORDO.equals(nuevo)) {
            estadoCambiado.fire(new EstadoCambiado(v.id));
        }
    }

    /** El chofer suelta el viaje (no puede ir): vuelve a quedar libre para otro chofer. */
    public void soltar(Viaje v, Usuario chofer, String motivo) {
        if (v.chofer == null || !v.chofer.id.equals(chofer.id)
                || !(Viaje.ASIGNADO.equals(v.estado) || Viaje.LLEGO.equals(v.estado))) {
            throw Errores.de(Status.CONFLICT, "Ese viaje ya no lo puedes soltar.");
        }
        String m = limpio(motivo);
        if (m == null) {
            throw Errores.de(Status.BAD_REQUEST, "Escribe por qué lo sueltas.");
        }
        OfertaDeViaje.anotar(v.id, chofer.id, OfertaDeViaje.SOLTO);
        v.chofer = null;
        v.unidad = null;
        v.asignadoPor = null;
        v.asignado = null;
        v.llego = null;
        v.estado = Viaje.SOLICITADO;
        v.pedido.repartidor = null;
        String antesSoltar = v.pedido.estado;
        v.pedido.estado = Pedido.NUEVO;
        v.pedido.actualizado = Instant.now();
        cambios.fire(new PedidoCambioDeEstado(v.pedido, antesSoltar, v.pedido.estado));
        Bitacora.anotar(chofer, v.negocio, ENTIDAD, v.id, chofer.nombre + " soltó el viaje " + v.pedido.folio, m);
        nuevo.fire(new ViajeNuevo(v.id, v.negocio.id, RolDeTurnos.activo(v.negocio)));
    }

    // ------------------------------------------------------------------ Cancelar

    /**
     * Cancela el viaje. El pasajero, antes de subir; el chofer, solo si llegó y el pasajero no salió;
     * la base, cuando sea (con motivo).
     */
    public void cancelar(Viaje v, String quien, String motivo, Usuario usuario, Cliente cliente) {
        String m = limpio(motivo);
        boolean puede = switch (quien) {
            case MensajeViaje.PASAJERO -> v.activo() && !Viaje.A_BORDO.equals(v.estado);
            case MensajeViaje.CHOFER -> Viaje.LLEGO.equals(v.estado);
            default -> v.activo();
        };
        if (!puede) {
            throw Errores.de(Status.CONFLICT, MensajeViaje.CHOFER.equals(quien)
                    ? "Solo puedes cancelar si ya llegaste y el pasajero no salió."
                    : "Ese viaje ya no se puede cancelar.");
        }
        if (m == null && !MensajeViaje.PASAJERO.equals(quien)) {
            throw Errores.de(Status.BAD_REQUEST, "Escribe el motivo de la cancelación.");
        }
        Instant ahoraC = Instant.now();
        if (MensajeViaje.PASAJERO.equals(quien) && v.programadoPara != null
                && ahoraC.isAfter(v.programadoPara.minus(CANCELAR_SIN_PROBLEMA))) {
            v.cancelacionTardia = true;
            m = (m == null ? "" : m + " · ") + "cancelación tardía (menos de 15 min antes)";
        }
        Usuario reservado = Viaje.PROGRAMADO.equals(v.estado) ? v.chofer : null;
        Usuario leTocaba = v.ofertaChofer;
        v.quitarOferta();
        rol.fire(new RolDeTurnos.Revisar(v.negocio.id));
        if (leTocaba != null) {
            avisos.fire(new Aviso(leTocaba.id, null, "Viaje " + v.pedido.folio + " cancelado",
                    "Conservas tu lugar en el rol.", "viaje-" + v.id, "/admin/mi-turno"));
        }
        v.estado = Viaje.CANCELADO;
        v.cancelado = ahoraC;
        v.canceladoPor = quien;
        v.motivoCancelacion = m;
        String antesCancelar = v.pedido.estado;
        v.pedido.estado = Pedido.CANCELADO;
        v.pedido.actualizado = v.cancelado;
        cambios.fire(new PedidoCambioDeEstado(v.pedido, antesCancelar, v.pedido.estado));
        String accion = "Canceló el viaje " + v.pedido.folio;
        if (cliente != null) {
            Bitacora.anotar(cliente, v.negocio, ENTIDAD, v.id, accion, m);
        } else if (usuario == null) {
            Bitacora.delSistema(v.negocio, ENTIDAD, v.id, v.pedido.clienteNombre + " (sin cuenta) canceló el viaje " + v.pedido.folio, m);
        } else {
            Bitacora.anotar(usuario, v.negocio, ENTIDAD, v.id, accion, m);
        }
        if (reservado != null) {
            avisos.fire(new Aviso(reservado.id, null, "Viaje programado " + v.pedido.folio + " cancelado",
                    cuando(v.programadoPara) + (m == null ? "" : " · " + m), "reserva-" + v.id, "/admin/mi-turno"));
        }
        if (MensajeViaje.PASAJERO.equals(quien)) {
            if (v.chofer != null && reservado == null) {
                avisos.fire(new Aviso(v.chofer.id, null, "Viaje " + v.pedido.folio + " cancelado",
                        "El pasajero canceló el viaje.", "viaje-" + v.id, "/admin/mi-turno"));
            }
        } else {
            estadoCambiado.fire(new EstadoCambiado(v.id));
        }
    }

    // ------------------------------------------------------------------ Mensajes

    public MensajeViaje mensaje(Viaje v, String de, String texto) {
        if (!v.activo()) {
            throw Errores.de(Status.CONFLICT, "El viaje ya terminó; ya no se pueden mandar mensajes.");
        }
        String t = limpio(texto);
        if (t == null) {
            throw Errores.de(Status.BAD_REQUEST, "Escribe el mensaje.");
        }
        MensajeViaje m = new MensajeViaje();
        m.viaje = v;
        m.de = de;
        m.texto = recortar(t, 300);
        m.creado = Instant.now();
        m.persist();
        String folio = v.pedido.folio;
        if (MensajeViaje.PASAJERO.equals(de)) {
            if (v.chofer != null) {
                avisos.fire(new Aviso(v.chofer.id, null, "💬 Pasajero · " + folio, m.texto, "msg-" + v.id, "/admin/mi-turno"));
            }
        } else if (v.pedido.cliente != null) {
            String quien = MensajeViaje.CHOFER.equals(de) && v.chofer != null ? v.chofer.nombre : v.negocio.nombre;
            avisos.fire(new Aviso(null, v.pedido.cliente.id, "💬 " + quien, m.texto, "msg-" + v.id, "/" + v.negocio.slug));
        }
        return m;
    }

    // ------------------------------------------------------------------ Utilidades

    static String texto(String estado) {
        return switch (estado) {
            case Viaje.SOLICITADO -> "solicitado";
            case Viaje.ASIGNADO -> "asignado";
            case Viaje.LLEGO -> "llegó por el pasajero";
            case Viaje.A_BORDO -> "pasajero a bordo";
            case Viaje.TERMINADO -> "terminado";
            case Viaje.CANCELADO -> "cancelado";
            default -> estado.toLowerCase();
        };
    }

    /** Lo que se le avisa al pasajero en cada cambio. */
    public static String mensajeParaPasajero(Viaje v) {
        return switch (v.estado) {
            case Viaje.ASIGNADO -> v.chofer.nombre + " va por ti en la unidad " + v.unidad.numero
                    + (v.unidad.placas == null ? "" : " (" + v.unidad.placas + ")") + ".";
            case Viaje.LLEGO -> "Tu taxi ya llegó: unidad " + v.unidad.numero + ". Sal cuando estés listo.";
            case Viaje.TERMINADO -> "Llegaste a tu destino. ¡Gracias por viajar con " + v.negocio.nombre + "!";
            case Viaje.CANCELADO -> "Tu viaje se canceló" + (v.motivoCancelacion == null ? "." : ": " + v.motivoCancelacion);
            case Viaje.SOLICITADO -> "Buscamos otro chofer para tu viaje.";
            default -> "Vas en camino.";
        };
    }

    static String limpio(String s) {
        if (s == null) return null;
        String t = s.trim().replaceAll("\\s+", " ");
        return t.isEmpty() ? null : t;
    }

    private static String recortar(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }

    /** Un sitio que muestra sus taxis libres en el mapa; {@code libres}: cuántos hay ahora en el mapa. */
    public record SitioMapa(String slug, String nombre, String color, int libres) {
    }

    /** Uno o más taxis libres de un sitio en un mismo cuadro del mapa (posición aproximada). */
    public record TaxiLibre(String sitio, double lat, double lng, int taxis) {
    }

    /** {@code metros}: qué tan aproximada es la posición (lado del cuadro). */
    public record Disponibles(List<SitioMapa> sitios, List<TaxiLibre> taxis, int metros) {
    }

    /**
     * Taxis libres para el mapa del pasajero: de los sitios donde el administrador lo activó y que esta
     * persona puede ver. Solo cuentan los choferes en servicio, sin viaje y con ubicación reciente; no
     * se dice quién es ni qué unidad, y la posición es el centro de un cuadro de unos 250 m
     * ({@link Geo#aproximada}). Los taxis de un mismo sitio en el mismo cuadro salen juntos.
     * {@code sitio} (opcional) filtra a un solo sitio.
     */
    public static Disponibles disponibles(boolean probador, String sitio) {
        Instant ahora = Instant.now();
        List<String> visibles = Negocio.estadosVisibles(probador);
        List<SitioMapa> sitios = new java.util.ArrayList<>();
        List<TaxiLibre> taxis = new java.util.ArrayList<>();
        for (TaxiSitio t : TaxiSitio.<TaxiSitio>list("mapaPasajero = true")) {
            Negocio n = Negocio.findById(t.negocioId);
            if (n == null || !n.tieneModulo(Modulo.TAXIS) || !visibles.contains(n.estado)) {
                continue;
            }
            List<Usuario> libres = libres(n);
            java.util.Set<Long> ids = new java.util.HashSet<>(libres.stream().map(c -> c.id).toList());
            java.util.Map<String, int[]> celdas = new java.util.TreeMap<>();
            UbicacionChofer.<UbicacionChofer>list("negocio", n).stream()
                    .filter(u -> ids.contains(u.choferId) && u.vigente(ahora))
                    .forEach(u -> celdas.computeIfAbsent(
                            Geo.aproximada(u.lat.doubleValue()) + "," + Geo.aproximada(u.lng.doubleValue()),
                            k -> new int[1])[0]++);
            int enMapa = celdas.values().stream().mapToInt(c -> c[0]).sum();
            sitios.add(new SitioMapa(n.slug, n.nombre, n.colorPrimario, enMapa));
            if (sitio != null && !sitio.isBlank() && !sitio.equals(n.slug)) {
                continue;
            }
            celdas.forEach((k, c) -> {
                String[] p = k.split(",");
                taxis.add(new TaxiLibre(n.slug, Double.parseDouble(p[0]), Double.parseDouble(p[1]), c[0]));
            });
        }
        sitios.sort(java.util.Comparator.comparing(SitioMapa::nombre));
        return new Disponibles(sitios, taxis, Geo.METROS_APROX);
    }

    /** Viajes del sitio para la base: en curso, programados y los que terminaron o se cancelaron hoy. */
    public static TaxiDtos.ViajesSitio deSitio(Negocio n) {
        List<ViajeDto> activos = Viaje.<Viaje>list("negocio = ?1 and estado in ?2 order by creado", n, Viaje.ACTIVOS)
                .stream().map(v -> dto(v, false)).toList();
        Instant inicio = mx.sierrasurenlinea.plataforma.comun.Hora.hoy()
                .atStartOfDay(mx.sierrasurenlinea.plataforma.comun.Hora.ZONA).toInstant();
        List<ViajeDto> deHoy = Viaje.<Viaje>list("negocio = ?1 and estado not in ?2 and creado >= ?3 order by creado desc",
                n, Viaje.ACTIVOS, inicio).stream().map(v -> dto(v, false)).toList();
        List<ViajeDto> programados = Viaje.<Viaje>list("negocio = ?1 and estado = ?2 order by programadoPara",
                n, Viaje.PROGRAMADO).stream().map(v -> dto(v, false)).toList();
        return new TaxiDtos.ViajesSitio(activos, programados, deHoy, RolDeTurnos.de(n), Sos.activasDe(n));
    }

    /** Un viaje del sitio para cambiarlo (bloqueado), o 404 si es de otro sitio. */
    public static Viaje delSitio(Negocio n, Long id) {
        Viaje v = paraCambiar(id);
        if (!v.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese viaje.");
        }
        return v;
    }
}
