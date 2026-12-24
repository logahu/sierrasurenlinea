package mx.sierrasurenlinea.modulos.pedidos;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.avisos.Notificador;
import mx.sierrasurenlinea.plataforma.catalogo.model.TipoEncargo;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.ordenes.EstadoCambiado;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;
import mx.sierrasurenlinea.plataforma.ordenes.PedidoCambioDeEstado;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Seguimiento de los encargos (mandados, comida y viajes en moto): lo que ve el cliente, su
 * cancelación antes de que alguien lo acepte y quién lo lleva. Corre en la transacción de quien llama.
 */
@ApplicationScoped
public class Encargos {

    static final Set<String> MODOS = TipoEncargo.MODOS;

    @Inject
    Event<PedidoCambioDeEstado> cambios;

    @Inject
    Event<EstadoCambiado> estadoCambiado;

    @Inject
    Event<Aviso> avisos;

    @Inject
    Notificador notificador;

    /** Para el equipo, ya guardado el cambio: a un usuario o, sin él, a quienes atienden el negocio. */
    record Aviso(Long usuarioId, Long pedidoId, String titulo, String cuerpo) {
    }

    void alAvisar(@Observes(during = TransactionPhase.AFTER_SUCCESS) Aviso a) {
        CompletableFuture.runAsync(() -> {
            if (a.usuarioId() == null) {
                notificador.avisoAlNegocio(a.pedidoId(), a.titulo(), a.cuerpo());
            } else {
                notificador.aviso(a.usuarioId(), null, a.titulo(), a.cuerpo(), "pedido-" + a.pedidoId(), "/admin/pedidos");
            }
        });
    }

    /** Quién lo lleva. El teléfono solo se da mientras el encargo está en curso. */
    public record RepartidorDto(String nombre, String avatar, String telefono) {
    }

    public record EncargoDto(Long id, String folio, String tipo, String modo, String estado, String entregar,
                             String colonia, String cuando, BigDecimal totalEstimado, Instant creado,
                             Instant actualizado, boolean prueba, RepartidorDto repartidor, boolean puedeCancelar) {
        static EncargoDto de(Pedido p) {
            Usuario r = p.repartidor;
            return new EncargoDto(p.id, p.folio, p.tipo, p.modo, p.estado, p.entregar, p.colonia, p.cuando,
                    p.totalEstimado, p.creado, p.actualizado, p.prueba,
                    r == null ? null : new RepartidorDto(r.nombre, r.avatar, p.activo() ? r.telefono : null),
                    cancelable(p));
        }
    }

    // ------------------------------------------------------------------ Cliente

    /** Sus encargos en curso con ese negocio, del más reciente al más viejo. */
    public List<EncargoDto> enCurso(Cliente c, String negocio) {
        return Pedido.<Pedido>find("select p from Pedido p left join fetch p.repartidor where p.cliente = ?1"
                        + " and p.negocio.slug = ?2 and p.modo in ?3 and p.estado in ?4 order by p.creado desc",
                c, negocio, MODOS, Pedido.ACTIVOS).page(0, 10).list().stream().map(EncargoDto::de).toList();
    }

    public EncargoDto ver(Cliente c, Long id) {
        return EncargoDto.de(mio(Pedido.findById(id), c));
    }

    /** El cliente cancela solo mientras nadie lo haya aceptado; después tiene que hablar con el repartidor. */
    public EncargoDto cancelar(Cliente c, Long id) {
        // Con candado: si al mismo tiempo lo aceptan, gana el primero.
        Pedido p = mio(Pedido.findById(id, LockModeType.PESSIMISTIC_WRITE), c);
        if (!cancelable(p)) {
            throw Errores.de(Status.CONFLICT, Pedido.CANCELADO.equals(p.estado) ? "Este encargo ya estaba cancelado."
                    : p.activo() ? "Ya aceptaron tu encargo. Llama o escribe para cancelarlo." : "Este encargo ya terminó.");
        }
        String antes = p.estado;
        p.estado = Pedido.CANCELADO;
        p.actualizado = Instant.now();
        cambios.fire(new PedidoCambioDeEstado(p, antes, p.estado));
        Bitacora.anotar(c, p.negocio, Bitacora.PEDIDO, p.id, "Canceló el pedido " + p.folio, null);
        avisos.fire(new Aviso(null, p.id, p.negocio.nombre + ": se canceló " + p.folio,
                p.clienteNombre + " canceló su encargo antes de que lo aceptaran."));
        return EncargoDto.de(p);
    }

    private static boolean cancelable(Pedido p) {
        return Pedido.NUEVO.equals(p.estado) && p.repartidor == null;
    }

    private static Pedido mio(Pedido p, Cliente c) {
        if (p == null || p.cliente == null || !p.cliente.id.equals(c.id) || !MODOS.contains(p.modo)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese encargo.");
        }
        return p;
    }

    // ------------------------------------------------------------------ Quién lo lleva

    /** Los que pueden llevarlo: del negocio y generales. Los de prueba, solo en pedidos de prueba. */
    public List<Usuario> repartidoresPara(Pedido p) {
        return Usuario.list("rol = ?1 and activo = true and (negocio = ?2 or negocio is null)"
                + (p.prueba ? "" : " and dePrueba = false") + " order by nombre", Rol.REPARTIDOR, p.negocio);
    }

    /**
     * Asigna o cambia al repartidor. Si nadie había aceptado el pedido, queda aceptado. Con
     * {@code repartidorId} null se libera para que otro lo tome, si todavía no va en camino.
     */
    public void asignar(Usuario quien, Pedido p, Long repartidorId) {
        if (!p.activo() || !p.aDomicilio()) {
            throw Errores.de(Status.CONFLICT, p.activo() ? "Este pedido no se lleva a domicilio." : "Este pedido ya terminó.");
        }
        Usuario antes = p.repartidor;
        Usuario nuevo = null;
        if (repartidorId == null) {
            if (Pedido.EN_CAMINO.equals(p.estado)) {
                throw Errores.de(Status.CONFLICT, "Ya va en camino: elige quién lo sigue llevando.");
            }
        } else {
            nuevo = repartidoresPara(p).stream().filter(u -> u.id.equals(repartidorId)).findFirst()
                    .orElseThrow(() -> Errores.de(Status.BAD_REQUEST, "Ese repartidor no está disponible para este negocio."));
        }
        if (antes == null ? nuevo == null : nuevo != null && antes.id.equals(nuevo.id)) {
            return;
        }
        p.repartidor = nuevo;
        p.actualizado = Instant.now();
        Bitacora.anotar(quien, p.negocio, Bitacora.PEDIDO, p.id, "Pedido " + p.folio + ": repartidor "
                + nombre(antes) + " → " + nombre(nuevo), null);
        if (nuevo != null) {
            avisos.fire(new Aviso(nuevo.id, p.id, "🛵 Te asignaron " + p.folio + " · " + p.negocio.nombre,
                    p.tipo + " · " + p.clienteNombre + " · " + p.entregar));
            if (Pedido.NUEVO.equals(p.estado)) {
                p.estado = Pedido.ACEPTADO;
                cambios.fire(new PedidoCambioDeEstado(p, Pedido.NUEVO, p.estado));
            }
            estadoCambiado.fire(new EstadoCambiado(p.id)); // el cliente ve quién lo lleva
        }
        if (antes != null) {
            avisos.fire(new Aviso(antes.id, p.id, p.folio + " ya no lo llevas tú",
                    nuevo == null ? "Quedó libre para otro repartidor." : "Ahora lo lleva " + nuevo.nombre + "."));
        }
    }

    private static String nombre(Usuario u) {
        return u == null ? "sin asignar" : u.nombre;
    }
}
