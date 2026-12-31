package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.clientes.DatosDeCliente;
import mx.sierrasurenlinea.plataforma.clientes.resource.ClienteResource;
import mx.sierrasurenlinea.plataforma.colonias.Colonia;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.comun.Hora;
import mx.sierrasurenlinea.plataforma.comun.LimiteVentana;
import mx.sierrasurenlinea.plataforma.comun.Ubicacion;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;
import mx.sierrasurenlinea.plataforma.ordenes.PedidoCambioDeEstado;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

/**
 * Pedir taxi sin cuenta. El invitado tiene la misma seguridad que quien tiene cuenta (chofer, foto,
 * placas y mapa), pero solo pide para ahora, un viaje a la vez, y los viajes largos o de noche piden
 * cuenta. Su celular no se confirma con un código (falta el número de WhatsApp de la plataforma):
 * por eso cada sitio decide si lo activa y el panel marca estos viajes como «sin cuenta».
 */
@ApplicationScoped
public class Invitados {

    /** Más lejos que esto de la base, se pide cuenta. */
    static final double KM_MAXIMO = 15;
    /** Veces que un celular puede dejar plantado al chofer antes de pedirle cuenta. */
    static final int PLANTONES = 2;
    /** Ya terminado, el viaje se puede ver, calificar y sumar a una cuenta nueva durante este tiempo. */
    static final Duration VISIBLE = Duration.ofHours(24);
    /** Después se borran su nombre, su celular y las ubicaciones. Lo dice el aviso de privacidad. */
    static final Duration CONSERVAR = Duration.ofDays(90);

    private static final SecureRandom AZAR = new SecureRandom();

    // Los celulares de una misma compañía pueden salir por la misma IP: el freno por IP es más amplio.
    final LimiteVentana porIp = new LimiteVentana(12, Duration.ofHours(1));
    final LimiteVentana porTelefono = new LimiteVentana(4, Duration.ofHours(1));

    @Inject
    Viajes viajes;

    @Inject
    Event<PedidoCambioDeEstado> cambios;

    public record Pedida(Viaje viaje, String clave) {
    }

    static boolean activo(Negocio n) {
        TaxiSitio t = TaxiSitio.findById(n.id);
        return n.tieneModulo(Modulo.TAXIS) && t != null && t.invitados;
    }

    public Pedida pedir(Negocio n, String nombre, String telefono, Viajes.Solicitud s, String ip) {
        if (!activo(n)) {
            throw Errores.de(Status.FORBIDDEN, "Para pedir a " + n.nombre + " crea tu cuenta o entra a la que ya tienes.");
        }
        String tel = Cliente.normalizarTelefono(telefono);
        if (tel == null) {
            throw Errores.de(Status.BAD_REQUEST, "Escribe los 10 dígitos de tu celular.");
        }
        if (s.programadoPara() != null) {
            throw Errores.de(Status.FORBIDDEN, "Para programar un viaje necesitas una cuenta.");
        }
        TaxiSitio t = TaxiSitio.de(n);
        if (t.esDeNoche(Hora.ahora().toLocalTime())) {
            throw Errores.de(Status.FORBIDDEN, "De " + t.nocturnoInicio + " a " + t.nocturnoFin
                    + " se necesita una cuenta para pedir taxi. Créala en 1 minuto o llama a la base.");
        }
        revisarDistancia(n, s);
        if (Viaje.count("invitado = true and canceladoPor = ?1 and pedido.clienteTelefono = ?2", MensajeViaje.CHOFER, tel) >= PLANTONES) {
            throw Errores.de(Status.FORBIDDEN, "Con este celular ya no se puede pedir sin cuenta, porque el chofer llegó "
                    + PLANTONES + " veces y nadie salió. Crea tu cuenta o llama a la base.");
        }
        if (Viaje.count("pedido.clienteTelefono = ?1 and estado in ?2", tel, Viaje.ACTIVOS) > 0) {
            throw Errores.de(Status.CONFLICT, "Ese celular ya tiene un viaje en curso.");
        }
        if (!porIp.permitir(ip) || !porTelefono.permitir(tel)) {
            throw Errores.de(429, "Se pidieron muchos viajes seguidos. Espera un rato o llama a la base.");
        }
        byte[] b = new byte[32];
        AZAR.nextBytes(b);
        String clave = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
        Viaje v = viajes.crear(new Viajes.Pasajero(null, Viajes.limpio(nombre), tel, false, hash(clave)), n, s);
        Bitacora.delSistema(n, Viajes.ENTIDAD, v.id, "Aceptó aviso de privacidad " + ClienteResource.VERSION_PRIVACIDAD
                + " y términos " + ClienteResource.VERSION_TERMINOS, "Viaje sin cuenta " + v.pedido.folio);
        return new Pedida(v, clave);
    }

    /**
     * Recogida y destino a menos de 15 km de la base (o del punto de recogida, si el sitio aún no marca
     * su base en el mapa). Lo que no está marcado debe ser una colonia del catálogo.
     */
    private static void revisarDistancia(Negocio n, Viajes.Solicitud s) {
        Ubicacion origen = Ubicacion.de(s.lat(), s.lng());
        Ubicacion base = n.lat == null || n.lng == null ? origen : Ubicacion.de(n.lat.doubleValue(), n.lng.doubleValue());
        revisarLugar(base, origen, s.origen(), "dónde te recogemos");
        revisarLugar(base, Ubicacion.de(s.destinoLat(), s.destinoLng()), s.destino(), "a dónde vas");
    }

    private static void revisarLugar(Ubicacion base, Ubicacion punto, String colonia, String cual) {
        if (punto == null && Colonia.porNombre(colonia).isEmpty()) {
            throw Errores.de(Status.BAD_REQUEST, "Marca en el mapa " + cual + " o elige una colonia de la lista.");
        }
        if (punto != null && base != null && Geo.km(base.lat(), base.lng(), punto.lat(), punto.lng()) > KM_MAXIMO) {
            throw Errores.de(Status.FORBIDDEN, "Para viajes a más de " + (int) KM_MAXIMO
                    + " km de la base se necesita una cuenta. Créala en 1 minuto o llama a la base.");
        }
    }

    /** El viaje de esa clave, o 404 si no existe o ya pasó un día desde que terminó. */
    static Viaje conClave(String clave, boolean bloquear) {
        Viaje v = clave == null || clave.isBlank() ? null
                : Viaje.<Viaje>find("invitadoHash", hash(clave)).firstResult();
        if (v != null && !v.activo()) {
            Instant fin = v.terminado != null ? v.terminado : v.cancelado;
            if (fin != null && fin.isBefore(Instant.now().minus(VISIBLE))) {
                v = null;
            }
        }
        if (v == null) {
            throw Errores.de(Status.NOT_FOUND, "Ese viaje ya no está disponible.");
        }
        if (bloquear) {
            Viaje.getEntityManager().refresh(v, LockModeType.PESSIMISTIC_WRITE);
        }
        return v;
    }

    /** Creó su cuenta (o entró) con el mismo celular: el viaje pasa a su cuenta y, si ya terminó, suma a su lealtad. */
    public Viaje sumarACuenta(Cliente c, String clave) {
        Viaje v = conClave(clave, true);
        if (!c.telefono.equals(v.pedido.clienteTelefono)) {
            throw Errores.de(Status.CONFLICT, "El viaje se pidió con otro celular.");
        }
        v.pedido.cliente = c;
        v.invitadoHash = null;
        Bitacora.anotar(c, v.negocio, Viajes.ENTIDAD, v.id, "Sumó a su cuenta el viaje " + v.pedido.folio, null);
        if (Pedido.ENTREGADO.equals(v.pedido.estado)) {
            cambios.fire(new PedidoCambioDeEstado(v.pedido, Pedido.EN_CAMINO, Pedido.ENTREGADO));
        }
        return v;
    }

    @Scheduled(every = "6h", delayed = "2m", identity = "taxis-invitados",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void olvidar() {
        olvidar(Instant.now());
    }

    /** Quita los datos personales de los viajes sin cuenta de hace más de 90 días. Devuelve cuántos. */
    @Transactional
    int olvidar(Instant ahora) {
        List<Viaje> viejos = Viaje.<Viaje>find("invitado = true and pedido.cliente is null and pedido.clienteTelefono <> '-'"
                + " and creado < ?1 and estado in ?2", ahora.minus(CONSERVAR), List.of(Viaje.TERMINADO, Viaje.CANCELADO))
                .page(0, 200).list();
        for (Viaje v : viejos) {
            Pedido p = v.pedido;
            Bitacora.update("accion = replace(accion, ?1, ?2) where entidad = ?3 and entidadId = ?4",
                    p.clienteNombre, "Un pasajero", Viajes.ENTIDAD, v.id);
            p.clienteNombre = DatosDeCliente.ELIMINADO;
            p.clienteTelefono = "-";
            p.entregar = "-";
            p.mensaje = "Datos personales eliminados a los 90 días.";
            p.notas = null;
            p.lat = null;
            p.lng = null;
            v.notas = null;
            v.origenReferencia = null;
            v.destinoReferencia = null;
            v.origenLat = null;
            v.origenLng = null;
            v.destinoLat = null;
            v.destinoLng = null;
            v.invitadoHash = null;
            MensajeViaje.delete("viaje", v);
            RutaDelViaje.borrar(v);
            CalificacionViaje.update("comentario = null where id = ?1", v.id);
        }
        return viejos.size();
    }

    static String hash(String clave) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(clave.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
