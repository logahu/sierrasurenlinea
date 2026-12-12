package mx.sierrasurenlinea.plataforma.clientes;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.seguridad.Contrasenas;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.fotos.Avatares;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.modulos.lealtad.MovimientoLealtad;
import mx.sierrasurenlinea.modulos.pedidos.Pedido;
import mx.sierrasurenlinea.modulos.pedidos.PedidoLinea;
import mx.sierrasurenlinea.modulos.pedidos.PushCliente;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Los datos son del cliente: los descarga, decide si recibe promociones y borra su cuenta,
 * todo desde «Mi cuenta» (reglas 3, 4 y 6 del checklist legal de SSL).
 */
@Path("/api/clientes")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed(SesionCliente.ROL)
public class MisDatosResource {

    /** Texto con que quedan los datos personales de una cuenta borrada. */
    static final String ELIMINADO = "Cliente eliminado";

    @Inject
    SesionCliente sesion;

    @Inject
    Avatares avatares;

    public record Promociones(boolean acepta) {
    }

    public record Baja(@NotBlank(message = "Escribe tu contraseña para confirmar.") String contrasena) {
    }

    public record Consentimientos(Instant privacidadAceptada, String privacidadVersion, Instant terminosAceptados,
                                  String terminosVersion, boolean aceptaPromociones, Instant promocionesCambio) {
    }

    public record LineaExportada(String nombre, int cantidad, BigDecimal precioUnitario, String persona,
                                 String detalle, String nota) {
    }

    public record PedidoExportado(String folio, String negocio, String tipo, String modo, String estado,
                                  String nombre, String telefono, String entregar, String colonia, String cuando,
                                  String notas, BigDecimal totalEstimado, BigDecimal lat, BigDecimal lng,
                                  Instant creado, List<LineaExportada> lineas) {
    }

    public record MovimientoExportado(String negocio, String tipo, int puntos, int sellos, String estado,
                                      String detalle, Instant creado) {
    }

    public record MisDatos(Instant generado, ClienteDto cuenta, String origen, Consentimientos consentimientos,
                           long dispositivosConAvisos, List<PedidoExportado> pedidos,
                           List<MovimientoExportado> lealtad) {
    }

    /** Todo lo que guardamos de mí, en un archivo que puedo descargar. */
    @GET
    @Path("/yo/datos")
    public Response descargar() {
        Cliente c = sesion.cliente();
        List<Pedido> pedidos = Pedido.<Pedido>find(
                "select p from Pedido p join fetch p.negocio where p.cliente = ?1 order by p.creado desc", c).list();
        Map<Long, List<LineaExportada>> lineas = pedidos.isEmpty() ? Map.of()
                : PedidoLinea.<PedidoLinea>list("pedido in ?1 order by orden", pedidos).stream()
                        .collect(Collectors.groupingBy(l -> l.pedido.id, Collectors.mapping(
                                l -> new LineaExportada(l.nombre, l.cantidad, l.precioUnitario, l.persona, l.detalle, l.nota),
                                Collectors.toList())));
        List<PedidoExportado> filas = pedidos.stream().map(p -> new PedidoExportado(p.folio, p.negocio.nombre, p.tipo,
                p.modo, p.estado, p.clienteNombre, p.clienteTelefono, p.entregar, p.colonia, p.cuando, p.notas,
                p.totalEstimado, p.lat, p.lng, p.creado, lineas.getOrDefault(p.id, List.of()))).toList();
        List<MovimientoExportado> lealtad = MovimientoLealtad.<MovimientoLealtad>find(
                        "select m from MovimientoLealtad m join fetch m.negocio where m.cliente = ?1 order by m.creado desc", c)
                .list().stream()
                .map(m -> new MovimientoExportado(m.negocio.nombre, m.tipo, m.puntos, m.sellos, m.estado, m.detalle, m.creado))
                .toList();
        MisDatos datos = new MisDatos(Instant.now(), ClienteDto.de(c), c.origen, consentimientos(c),
                PushCliente.count("cliente", c), filas, lealtad);
        String archivo = "mis-datos-sierrasurenlinea-" + c.telefono + ".json";
        return Response.ok(datos)
                .header("Content-Disposition", "attachment; filename=\"" + archivo + "\"")
                .header("Cache-Control", "no-store")
                .build();
    }

    /** Permiso aparte para promociones: se da o se quita en cualquier momento. */
    @PUT
    @Path("/yo/promociones")
    @Transactional
    public ClienteDto promociones(@NotNull Promociones p) {
        Cliente c = sesion.cliente();
        if (c.aceptaPromociones != p.acepta()) {
            c.aceptaPromociones = p.acepta();
            c.promocionesCambio = Instant.now();
            Bitacora.anotar(c, null, Bitacora.CLIENTE, c.id,
                    p.acepta() ? "Aceptó recibir promociones" : "Dejó de recibir promociones", null);
        }
        return ClienteDto.de(c);
    }

    /**
     * Borra mi cuenta. Los pedidos se conservan como registro de las operaciones de cada negocio,
     * pero sin mis datos personales (nombre, teléfono, dirección, ubicación y notas). No se puede
     * mientras tenga pedidos en curso o por pagar.
     */
    @POST
    @Path("/yo/baja")
    @Transactional
    public Response borrarCuenta(@Valid @NotNull Baja b) {
        Cliente c = sesion.cliente();
        if (!c.tieneContrasena() || !Contrasenas.coincide(b.contrasena(), c.contrasenaHash)) {
            throw Errores.de(Status.BAD_REQUEST, "La contraseña no es correcta.");
        }
        long enCurso = Pedido.count("cliente = ?1 and estado in ?2", c,
                List.of(Pedido.POR_PAGAR, Pedido.NUEVO, Pedido.ACEPTADO, Pedido.EN_CAMINO));
        if (enCurso > 0) {
            throw Errores.de(Status.CONFLICT, "Tienes pedidos en curso. Cuando terminen podrás borrar tu cuenta.");
        }
        anonimizar(c);
        return Response.noContent().build();
    }

    private void anonimizar(Cliente c) {
        var em = Pedido.getEntityManager();
        em.createQuery("update PedidoLinea l set l.persona = null, l.nota = null"
                        + " where l.pedido in (select p from Pedido p where p.cliente = :c)")
                .setParameter("c", c).executeUpdate();
        em.createQuery("update Viaje v set v.origenReferencia = null, v.destinoReferencia = null, v.origenLat = null,"
                        + " v.origenLng = null, v.destinoLat = null, v.destinoLng = null, v.notas = null"
                        + " where v.pedido in (select p from Pedido p where p.cliente = :c)")
                .setParameter("c", c).executeUpdate();
        em.createQuery("update Pago g set g.clienteNombre = :n, g.clienteTelefono = '-'"
                        + " where g.pedido in (select p from Pedido p where p.cliente = :c)")
                .setParameter("n", ELIMINADO).setParameter("c", c).executeUpdate();
        em.createQuery("update Pedido p set p.clienteNombre = :n, p.clienteTelefono = '-', p.entregar = '-',"
                        + " p.notas = null, p.lat = null, p.lng = null, p.mensaje = :m where p.cliente = :c")
                .setParameter("n", ELIMINADO)
                .setParameter("m", "Datos personales eliminados a petición del cliente.")
                .setParameter("c", c).executeUpdate();
        PushCliente.delete("cliente", c);
        // La bitácora conserva qué pasó, pero ya no a nombre de la persona.
        em.createQuery("update Bitacora b set b.actorNombre = :n where b.actorTipo = 'CLIENTE' and b.actorId = :id")
                .setParameter("n", ELIMINADO).setParameter("id", c.id).executeUpdate();

        String carpeta = Avatares.carpetaDeCliente(c.id);
        avatares.borrarAnterior(c.avatar, null, carpeta);
        c.avatar = null;
        c.nombre = ELIMINADO;
        // El teléfono queda libre para una cuenta nueva; la «X» nunca coincide con un número real.
        c.telefono = "X" + String.format("%09d", c.id);
        c.correo = null;
        c.direccion = null;
        c.lat = null;
        c.lng = null;
        c.contrasenaHash = null;
        c.aceptaPromociones = false;
        c.promocionesCambio = Instant.now();
        c.activo = false;
        c.eliminado = Instant.now();
        Bitacora.anotar(c, null, Bitacora.CLIENTE, c.id, "Borró su cuenta (datos personales anonimizados)", null);
    }

    static Consentimientos consentimientos(Cliente c) {
        return new Consentimientos(c.privacidadAceptada, c.privacidadVersion, c.terminosAceptados, c.terminosVersion,
                c.aceptaPromociones, c.promocionesCambio);
    }
}
