package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.ChoferBreve;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.LugarDto;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.MiRol;
import mx.sierrasurenlinea.modulos.taxis.TaxiDtos.RolDto;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.comun.Hora;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import org.jboss.logging.Logger;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Rol de turnos de un sitio: la fila de choferes libres. Al primero se le ofrece el siguiente viaje.
 *
 * <ul>
 *   <li>Está en la fila quien puede ir por alguien ya: en servicio, con unidad y sin viaje
 *       ({@link Viajes#libres}). Entra al final al iniciar turno, regresar de comida o permiso, o
 *       terminar un viaje; sale al tomar un viaje, ir a comer, pedir permiso o terminar turno.</li>
 *   <li>Si rechaza el viaje o no contesta a tiempo, pasa al final y se le ofrece al que sigue.</li>
 *   <li>Si el pasajero cancela antes de que llegue, regresa al frente.</li>
 *   <li>Cada viaje se ofrece una vez a cada chofer. Si nadie lo toma queda abierto: lo toma quien
 *       quiera o lo asigna la base.</li>
 *   <li>La base puede mover lugares (queda en el historial) y asignar a quien quiera.</li>
 * </ul>
 *
 * La fila no se mueve en cada operación: {@link #alDia} la compara con quién está libre ahora y la
 * pone al día. Se llama al cambiar algo (después de guardar), al consultar y al vencer una oferta.
 *
 * <p><b>Orden de los bloqueos:</b> primero el sitio y luego los viajes. Quien ya tiene bloqueado un
 * viaje no llama a esta clase: dispara {@link Revisar}.
 */
@ApplicationScoped
public class RolDeTurnos {

    static final String ENTIDAD = "ROL";
    static final int SEGUNDOS_MIN = 15;
    static final int SEGUNDOS_MAX = 120;

    private static final Logger LOG = Logger.getLogger(RolDeTurnos.class);

    @Inject
    Event<Viajes.Aviso> avisos;

    /** Algo cambió en el sitio (un viaje, un chofer): hay que revisar su fila después de guardar. */
    public record Revisar(Long negocioId) {
    }

    void alCambiar(@Observes(during = TransactionPhase.AFTER_SUCCESS) Revisar r) {
        CompletableFuture.runAsync(() -> sinFallar(r.negocioId()));
    }

    private void sinFallar(Long negocioId) {
        try {
            alDia(negocioId, Instant.now());
        } catch (RuntimeException e) {
            LOG.warnf(e, "Taxis: no se pudo revisar el rol del sitio %d", negocioId);
        }
    }

    static boolean activo(Negocio n) {
        TaxiSitio t = TaxiSitio.findById(n.id);
        return t != null && t.rolTurnos;
    }

    // ------------------------------------------------------------------ Poner al día

    /**
     * Pone al día la fila y las ofertas del sitio, en su propia transacción. Sin rol no hace nada. No se llama
     * dentro de otra: cada petición ocuparía dos conexiones y, con varias a la vez, se quedarían esperando.
     */
    public void alDia(Long negocioId, Instant ahora) {
        boolean ofrecio = QuarkusTransaction.requiringNew().call(() -> {
            TaxiSitio t = TaxiSitio.findById(negocioId);
            return t != null && t.rolTurnos && revisar(bloquear(negocioId), ahora);
        });
        if (ofrecio) {
            // Por si nadie consulta mientras tanto: al vencer, se le ofrece al que sigue.
            int segundos = QuarkusTransaction.requiringNew()
                    .call(() -> TaxiSitio.<TaxiSitio>findById(negocioId).rolSegundos);
            CompletableFuture.runAsync(() -> sinFallar(negocioId),
                    CompletableFuture.delayedExecutor(segundos + 1L, TimeUnit.SECONDS));
        }
    }

    private static TaxiSitio bloquear(Long negocioId) {
        TaxiSitio t = TaxiSitio.findById(negocioId);
        if (t != null) {
            TaxiSitio.getEntityManager().refresh(t, LockModeType.PESSIMISTIC_WRITE);
        }
        return t;
    }

    /** Con el sitio ya bloqueado. Devuelve si le ofreció algún viaje a alguien. */
    private boolean revisar(TaxiSitio t, Instant ahora) {
        if (!t.rolTurnos) {
            return false;
        }
        Negocio n = Negocio.findById(t.negocioId);
        Map<Long, Usuario> libres = Viajes.libres(n).stream()
                .collect(Collectors.toMap(c -> c.id, Function.identity(), (a, b) -> a));
        List<LugarEnRol> fila = ponerEnFila(n, libres);

        List<Viaje> esperan = Viaje.<Viaje>find("negocio = ?1 and estado = ?2 order by creado", n, Viaje.SOLICITADO)
                .withLock(LockModeType.PESSIMISTIC_WRITE).list();
        for (Viaje v : esperan) {
            if (v.ofertaChofer == null) {
                continue;
            }
            if (!libres.containsKey(v.ofertaChofer.id)) {
                v.quitarOferta(); // se fue a comer, terminó su turno…: no cuenta como rechazo
            } else if (!v.ofertaVence.isAfter(ahora)) {
                dejoPasar(n, v, v.ofertaChofer, OfertaDeViaje.SIN_RESPUESTA, null);
                fila = LugarEnRol.fila(n.id);
            }
        }

        Set<Long> conOferta = esperan.stream().filter(v -> v.ofertaChofer != null).map(v -> v.ofertaChofer.id)
                .collect(Collectors.toCollection(HashSet::new));
        boolean ofrecio = false;
        for (Viaje v : esperan) {
            if (v.ofertaChofer != null || v.rolAbierto || fila.isEmpty()) {
                continue;
            }
            Set<Long> pasaron = OfertaDeViaje.yaLoDejaronPasar(v.id);
            List<LugarEnRol> faltan = fila.stream().filter(l -> !pasaron.contains(l.choferId)).toList();
            if (faltan.isEmpty()) {
                abrir(n, v, libres.values());
                continue;
            }
            LugarEnRol sigue = faltan.stream().filter(l -> !conOferta.contains(l.choferId)).findFirst().orElse(null);
            if (sigue == null) {
                continue; // los que faltan están contestando otro viaje
            }
            v.ofertaChofer = libres.get(sigue.choferId);
            v.ofertaVence = ahora.plusSeconds(t.rolSegundos);
            conOferta.add(sigue.choferId);
            ofrecio = true;
            avisos.fire(new Viajes.Aviso(sigue.choferId, null, "🚕 Te toca el viaje " + v.pedido.folio,
                    "Recoge en " + v.origenColonia + (v.origenReferencia == null ? "" : " · " + v.origenReferencia)
                            + ". Tienes " + t.rolSegundos + " segundos para aceptarlo.",
                    "viaje-" + v.id, "/admin/mi-turno"));
        }
        return ofrecio;
    }

    /** Saca a los que ya no están libres y forma a los que acaban de quedar libres, por orden de llegada. */
    private static List<LugarEnRol> ponerEnFila(Negocio n, Map<Long, Usuario> libres) {
        List<LugarEnRol> fila = new ArrayList<>();
        for (LugarEnRol l : LugarEnRol.fila(n.id)) {
            if (libres.containsKey(l.choferId)) {
                fila.add(l);
            } else {
                l.delete();
            }
        }
        Set<Long> formados = fila.stream().map(l -> l.choferId).collect(Collectors.toSet());
        record Llega(Usuario chofer, Instant desde, boolean alFrente) {
        }
        Map<Long, List<MovimientoAsistencia>> movs = Asistencia.delDia(n, Hora.hoy());
        List<Llega> llegan = libres.values().stream().filter(c -> !formados.contains(c.id)).map(c -> {
            Instant desde = movs.get(c.id).get(movs.get(c.id).size() - 1).hora;
            Viaje ultimo = Viaje.<Viaje>find("chofer = ?1 and asignado is not null order by asignado desc", c).firstResult();
            Instant fin = ultimo == null ? null : ultimo.terminado != null ? ultimo.terminado : ultimo.cancelado;
            boolean suyo = fin != null && fin.isAfter(desde);
            return new Llega(c, suyo ? fin : desde, suyo && Viaje.CANCELADO.equals(ultimo.estado)
                    && MensajeViaje.PASAJERO.equals(ultimo.canceladoPor) && ultimo.llego == null && ultimo.aBordo == null);
        }).sorted(Comparator.comparing(Llega::desde).thenComparing(l -> l.chofer().id)).toList();
        for (Llega l : llegan) {
            LugarEnRol lugar = new LugarEnRol();
            lugar.choferId = l.chofer().id;
            lugar.negocioId = n.id;
            lugar.entro = l.desde();
            if (l.alFrente()) {
                lugar.orden = fila.isEmpty() ? 0 : fila.get(0).orden - 1;
                fila.add(0, lugar);
            } else {
                lugar.orden = fila.isEmpty() ? 0 : fila.get(fila.size() - 1).orden + 1;
                fila.add(lugar);
            }
            lugar.persist();
        }
        return fila;
    }

    /** El chofer rechazó el viaje o se le acabó el tiempo: pasa al final de la fila. */
    private static void dejoPasar(Negocio n, Viaje v, Usuario chofer, String resultado, Usuario quien) {
        v.quitarOferta();
        OfertaDeViaje.anotar(v.id, chofer.id, resultado);
        LugarEnRol suyo = LugarEnRol.findById(chofer.id);
        if (suyo != null) {
            List<LugarEnRol> fila = LugarEnRol.fila(n.id);
            suyo.orden = fila.get(fila.size() - 1).orden + 1;
        }
        String detalle = "Pasa al final del rol";
        if (quien != null) {
            Bitacora.anotar(quien, n, Viajes.ENTIDAD, v.id, chofer.nombre + " rechazó el viaje " + v.pedido.folio, detalle);
        } else {
            Bitacora.delSistema(n, Viajes.ENTIDAD, v.id, chofer.nombre + " no contestó el viaje " + v.pedido.folio, detalle);
        }
    }

    private void abrir(Negocio n, Viaje v, Iterable<Usuario> libres) {
        v.rolAbierto = true;
        Bitacora.delSistema(n, Viajes.ENTIDAD, v.id, "Nadie del rol tomó el viaje " + v.pedido.folio,
                "Queda abierto: lo toma cualquier chofer libre o lo asigna la base");
        for (Usuario c : libres) {
            avisos.fire(new Viajes.Aviso(c.id, null, "🚕 Viaje " + v.pedido.folio + " sin chofer",
                    "Lo puede tomar cualquiera. Recoger en " + v.origenColonia + ".", "viaje-" + v.id, "/admin/mi-turno"));
        }
    }

    // ------------------------------------------------------------------ Chofer

    /** El chofer no quiere el viaje que se le ofreció. */
    public void rechazar(Usuario chofer, Long viajeId) {
        TaxiSitio t = bloquear(chofer.negocio.id);
        Viaje v = Viajes.delSitio(chofer.negocio, viajeId);
        if (t == null || !v.ofrecidoA(chofer)) {
            throw Errores.de(Status.CONFLICT, "Ese viaje ya no te toca a ti.");
        }
        dejoPasar(chofer.negocio, v, chofer, OfertaDeViaje.RECHAZO, chofer);
        // Al guardar se le ofrece al que sigue.
        revisiones.fire(new Revisar(chofer.negocio.id));
    }

    @Inject
    Event<Revisar> revisiones;

    /** Con rol, el chofer solo toma el viaje que se le ofreció o uno que quedó abierto. */
    static void puedeTomar(Viaje v, Usuario chofer) {
        if (activo(v.negocio) && !v.rolAbierto && !v.ofrecidoA(chofer)) {
            throw Errores.de(Status.CONFLICT, "Ese viaje le toca a otro chofer del rol.");
        }
    }

    /** El lugar del chofer; sin rol en el sitio, {@code activo = false}. */
    static MiRol mio(Usuario chofer) {
        TaxiSitio t = TaxiSitio.findById(chofer.negocio.id);
        if (t == null || !t.rolTurnos) {
            return new MiRol(false, TaxiSitio.SEGUNDOS, null, 0, null, null);
        }
        List<Long> fila = LugarEnRol.fila(chofer.negocio.id).stream().map(l -> l.choferId).toList();
        int i = fila.indexOf(chofer.id);
        Viaje v = Viaje.<Viaje>find("ofertaChofer = ?1 and estado = ?2", chofer, Viaje.SOLICITADO)
                .stream().filter(x -> x.ofertaVence != null).findFirst().orElse(null);
        return new MiRol(true, t.rolSegundos, i < 0 ? null : i + 1, fila.size(), v == null ? null : v.id,
                v == null ? null : restan(v, Instant.now()));
    }

    static int restan(Viaje v, Instant ahora) {
        return (int) Math.max(0, Duration.between(ahora, v.ofertaVence).toSeconds());
    }

    // ------------------------------------------------------------------ Base

    /** La fila como la ve la base, con el viaje que cada quien está contestando. */
    static RolDto de(Negocio n) {
        TaxiSitio t = TaxiSitio.findById(n.id);
        if (t == null || !t.rolTurnos) {
            return new RolDto(false, t == null ? TaxiSitio.SEGUNDOS : t.rolSegundos, List.of());
        }
        Map<Long, String> unidades = ChoferDia.<ChoferDia>list("unidad.negocio = ?1 and llave.fecha = ?2", n, Hora.hoy())
                .stream().collect(Collectors.toMap(d -> d.chofer.id, d -> d.unidad.numero, (a, b) -> a));
        // El viaje pudo leerse antes en esta misma consulta, cuando aún no se ofrecía: Hibernate conserva esos datos.
        Map<Long, Viaje> ofertas = Viaje.<Viaje>list("negocio = ?1 and estado = ?2 and ofertaChofer is not null", n,
                Viaje.SOLICITADO).stream().filter(v -> v.ofertaChofer != null).collect(Collectors.toMap(v -> v.ofertaChofer.id, Function.identity(), (a, b) -> a));
        Instant ahora = Instant.now();
        List<LugarDto> fila = new ArrayList<>();
        for (LugarEnRol l : LugarEnRol.fila(n.id)) {
            Viaje v = ofertas.get(l.choferId);
            fila.add(new LugarDto(fila.size() + 1, ChoferBreve.de(Usuario.findById(l.choferId)), unidades.get(l.choferId),
                    l.entro, v == null ? null : v.pedido.folio, v == null ? null : restan(v, ahora)));
        }
        return new RolDto(true, t.rolSegundos, fila);
    }

    /** La base cambia el lugar de un chofer (1 = el primero); los demás se recorren. */
    public void mover(Negocio n, Long choferId, int lugar, Usuario quien) {
        TaxiSitio t = bloquear(n.id);
        if (t == null || !t.rolTurnos) {
            throw Errores.de(Status.CONFLICT, "El sitio no usa el rol de turnos.");
        }
        List<LugarEnRol> fila = new ArrayList<>(LugarEnRol.fila(n.id));
        int de = -1;
        for (int i = 0; i < fila.size(); i++) {
            if (fila.get(i).choferId.equals(choferId)) {
                de = i;
            }
        }
        if (de < 0) {
            throw Errores.de(Status.CONFLICT, "Ese chofer ya no está en el rol.");
        }
        int a = Math.max(0, Math.min(fila.size() - 1, lugar - 1));
        if (a == de) {
            return;
        }
        fila.add(a, fila.remove(de));
        for (int i = 0; i < fila.size(); i++) {
            fila.get(i).orden = i;
        }
        Usuario chofer = Usuario.findById(choferId);
        Bitacora.anotar(quien, n, ENTIDAD, choferId, "Movió a " + chofer.nombre + " en el rol",
                "Lugar " + (de + 1) + " → " + (a + 1));
    }

    /** Activa o apaga el rol y cambia el tiempo para contestar: el administrador y el presidente; la base no. */
    public void configurar(Negocio n, boolean activo, int segundos, Usuario quien) {
        if (Rol.BASE.equals(quien.rol)) {
            throw Errores.de(Status.FORBIDDEN, "El rol de turnos lo activa el presidente del sitio.");
        }
        if (segundos < SEGUNDOS_MIN || segundos > SEGUNDOS_MAX) {
            throw Errores.de(Status.BAD_REQUEST, "El tiempo para contestar va de " + SEGUNDOS_MIN + " a " + SEGUNDOS_MAX + " segundos.");
        }
        TaxiSitio.de(n);
        TaxiSitio.flush();
        TaxiSitio t = bloquear(n.id);
        if (t.rolTurnos == activo && t.rolSegundos == segundos) {
            return;
        }
        String antes = texto(t);
        t.rolTurnos = activo;
        t.rolSegundos = segundos;
        t.actualizado = Instant.now();
        if (!activo) {
            LugarEnRol.delete("negocioId", n.id);
            Viaje.<Viaje>find("negocio = ?1 and estado = ?2", n, Viaje.SOLICITADO)
                    .withLock(LockModeType.PESSIMISTIC_WRITE).list().forEach(v -> {
                        v.quitarOferta();
                        v.rolAbierto = false;
                    });
        }
        Bitacora.anotar(quien, n, ENTIDAD, n.id, "Cambió el rol de turnos", antes + " → " + texto(t));
        revisiones.fire(new Revisar(n.id));
    }

    private static String texto(TaxiSitio t) {
        return t.rolTurnos ? "activo, " + t.rolSegundos + " s para contestar" : "apagado";
    }
}
