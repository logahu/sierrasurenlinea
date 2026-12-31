package mx.sierrasurenlinea.modulos.taxis;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.comun.Ubicacion;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Botón SOS de un viaje en curso (con chofer asignado, en el punto de recogida o a bordo). Lo activan el
 * pasajero o el chofer y avisa al momento a la base y al presidente del sitio, con la ubicación del taxi.
 *
 * <ul>
 *   <li>La otra parte del viaje <b>no se entera</b>: el pasajero puede pedir ayuda por el chofer y al revés.</li>
 *   <li>Mientras está activa, el recorrido se anota más seguido ({@link RutaDelViaje}) y la base puede ver la
 *       ruta de ese viaje aunque el presidente no se lo haya activado.</li>
 *   <li>La cierra la base o el presidente con una nota («atendida»), o quien la activó si fue un error
 *       («cancelada»). No se borra y todo queda en la bitácora.</li>
 *   <li>No sustituye al 911: la app lo dice al activarla.</li>
 * </ul>
 */
@ApplicationScoped
public class Sos {

    @Inject
    Event<Viajes.Aviso> avisos;

    /** Al activarla: la ubicación del celular de quien la activa, si la dio. */
    public record Activacion(Double lat, Double lng) {
    }

    /** Al cerrarla, qué se hizo. */
    public record Cierre(@Size(max = 300) String nota) {
    }

    /** Lo que ve quien la activó. */
    public record MiAlerta(Long id, String estado, Instant creada) {
        static MiAlerta de(AlertaSos a) {
            return a == null ? null : new MiAlerta(a.id, a.estado, a.creada);
        }
    }

    /**
     * Lo que ven la base y el presidente: el viaje, quién la activó, a quién llamar y dónde va el taxi
     * ({@code lat}/{@code lng}: la del taxi si es reciente; si no, la del celular al activarla).
     */
    public record Alerta(Long id, Long viajeId, String folio, String quien, String origen, String destino,
                         String unidad, String chofer, String telefonoChofer, String pasajero, String telefonoPasajero,
                         BigDecimal lat, BigDecimal lng, Instant ubicacionDe, Instant creada) {
    }

    // ------------------------------------------------------------------ Activar y cancelar

    /** Activa la alerta (o, si ya estaba activa, actualiza dónde está). {@code quien}: PASAJERO o CHOFER. */
    public AlertaSos activar(Viaje v, String quien, Activacion a, Usuario chofer, Cliente cliente) {
        if (!Viaje.CON_CHOFER.contains(v.estado)) {
            throw Errores.de(Status.CONFLICT, "El SOS se activa durante un viaje en curso. Si estás en peligro, llama al 911.");
        }
        Ubicacion p = a == null ? null : Ubicacion.de(a.lat(), a.lng());
        AlertaSos x = AlertaSos.activaDe(v, quien);
        if (x != null) {
            if (p != null) {
                x.lat = p.lat();
                x.lng = p.lng();
            }
            return x;
        }
        x = new AlertaSos();
        x.viaje = v;
        x.negocio = v.negocio;
        x.quien = quien;
        x.creada = Instant.now();
        if (p != null) {
            x.lat = p.lat();
            x.lng = p.lng();
        } else if (v.chofer != null) {
            UbicacionChofer u = UbicacionChofer.findById(v.chofer.id);
            if (u != null) {
                x.lat = u.lat;
                x.lng = u.lng;
            }
        }
        x.persist();
        String accion = "Activó el SOS del viaje " + v.pedido.folio;
        if (chofer != null) Bitacora.anotar(chofer, v.negocio, Viajes.ENTIDAD, v.id, accion, null);
        else if (cliente != null) Bitacora.anotar(cliente, v.negocio, Viajes.ENTIDAD, v.id, accion, null);
        else Bitacora.delSistema(v.negocio, Viajes.ENTIDAD, v.id, v.pedido.clienteNombre + " (sin cuenta) activó el SOS del viaje "
                + v.pedido.folio, null);
        avisar(x, "🚨 SOS " + (MensajeViaje.CHOFER.equals(quien) ? "del chofer" : "del pasajero") + unidad(v),
                "Viaje " + v.pedido.folio + ": " + v.origenColonia + " → " + v.destinoColonia
                        + ". Abre el panel para ver dónde va el taxi y llama.");
        return x;
    }

    /** Quien la activó dice que está bien. */
    public void cancelar(Viaje v, String quien, Usuario chofer, Cliente cliente) {
        AlertaSos x = AlertaSos.activaDe(v, quien);
        if (x == null) {
            return;
        }
        x.estado = AlertaSos.CANCELADA;
        x.cerrada = Instant.now();
        x.nota = "Quien la activó dijo que está bien.";
        String accion = "Canceló el SOS del viaje " + v.pedido.folio + " (dijo que está bien)";
        if (chofer != null) Bitacora.anotar(chofer, v.negocio, Viajes.ENTIDAD, v.id, accion, null);
        else if (cliente != null) Bitacora.anotar(cliente, v.negocio, Viajes.ENTIDAD, v.id, accion, null);
        else Bitacora.delSistema(v.negocio, Viajes.ENTIDAD, v.id, v.pedido.clienteNombre + " (sin cuenta) canceló el SOS del viaje "
                + v.pedido.folio, null);
        avisar(x, "SOS cancelado" + unidad(v), "Quien lo activó en el viaje " + v.pedido.folio
                + " dijo que está bien. Si tienes dudas, llámale.");
    }

    /** La de quien pregunta, mientras esté activa (null si no hay). */
    public static MiAlerta mia(Viaje v, String quien) {
        return MiAlerta.de(AlertaSos.activaDe(v, quien));
    }

    // ------------------------------------------------------------------ Base y presidente

    /** Las activas del sitio, de la más vieja a la más nueva. */
    public static List<Alerta> activasDe(Negocio n) {
        return AlertaSos.<AlertaSos>list("negocio = ?1 and estado = ?2 order by creada", n, AlertaSos.ACTIVA).stream()
                .map(Sos::alerta).toList();
    }

    /** La base o el presidente la dan por atendida, con lo que se hizo. */
    public List<Alerta> atender(Negocio n, Long id, String nota, Usuario u) {
        AlertaSos x = AlertaSos.findById(id);
        if (x == null || !x.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe esa alerta.");
        }
        if (!AlertaSos.ACTIVA.equals(x.estado)) {
            return activasDe(n);
        }
        String texto = nota == null || nota.isBlank() ? null : nota.trim();
        if (texto == null) {
            throw Errores.de(Status.BAD_REQUEST, "Escribe qué se hizo (por ejemplo: «Se le llamó, está bien»).");
        }
        x.estado = AlertaSos.ATENDIDA;
        x.cerrada = Instant.now();
        x.atendio = u;
        x.nota = texto;
        Bitacora.anotar(u, n, Viajes.ENTIDAD, x.viaje.id, "Atendió el SOS del viaje " + x.viaje.pedido.folio, texto);
        return activasDe(n);
    }

    /** El viaje tuvo (o tiene) una alerta: la base puede ver su ruta. */
    static boolean huboEn(Viaje v) {
        return AlertaSos.count("viaje", v) > 0;
    }

    private static Alerta alerta(AlertaSos a) {
        Viaje v = a.viaje;
        BigDecimal lat = a.lat;
        BigDecimal lng = a.lng;
        Instant de = a.creada;
        if (v.chofer != null) {
            UbicacionChofer u = UbicacionChofer.findById(v.chofer.id);
            // El taxi manda su ubicación cada ~10 s: es lo más reciente de dónde va el viaje.
            if (u != null && u.vigente(Instant.now())) {
                lat = u.lat;
                lng = u.lng;
                de = u.actualizado;
            }
        }
        return new Alerta(a.id, v.id, v.pedido.folio, a.quien, v.origenColonia, v.destinoColonia,
                v.unidad == null ? null : v.unidad.numero, v.chofer == null ? null : v.chofer.nombre,
                v.chofer == null ? null : v.chofer.telefono, v.pedido.clienteNombre, v.pedido.clienteTelefono,
                lat, lng, de, a.creada);
    }

    private static String unidad(Viaje v) {
        return v.unidad == null ? "" : " · Unidad " + v.unidad.numero;
    }

    /** A la base y al presidente del sitio (nunca a la otra parte del viaje). */
    private void avisar(AlertaSos x, String titulo, String cuerpo) {
        for (Usuario u : Usuario.<Usuario>list("negocio = ?1 and rol in ?2 and activo = true", x.negocio,
                List.of(Rol.BASE, Rol.ENCARGADO))) {
            avisos.fire(new Viajes.Aviso(u.id, null, titulo, cuerpo, "sos-" + x.id,
                    "/admin/negocios/" + x.negocio.slug + "/taxis"));
        }
    }
}
