package mx.turamohoy.lealtad;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import mx.turamohoy.admin.Errores;
import mx.turamohoy.catalogo.model.Negocio;
import mx.turamohoy.clientes.Cliente;
import mx.turamohoy.clientes.SesionCliente;
import mx.turamohoy.historial.Bitacora;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * El programa de lealtad del lado del cliente: qué ofrece un negocio (público), sus tarjetas, su saldo
 * y el canje de premios. Los puntos valen solo en el negocio donde se ganaron.
 */
@Path("/api")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class LealtadClienteResource {

    @Inject
    SesionCliente sesionCliente;

    public record PremioDto(Long id, String nombre, String descripcion, int puntos, String fotoUrl, boolean agotado) {
        static PremioDto de(Recompensa r) {
            return new PremioDto(r.id, r.nombre, r.descripcion, r.puntos, r.fotoUrl, r.agotada());
        }
    }

    /** Lo que el negocio ofrece; sin datos de nadie. */
    public record Programa(String negocioSlug, String negocioNombre, boolean activo, boolean sellosActivo,
                           int sellosMeta, BigDecimal gratisTope, boolean puntosActivo, int pesosPorPunto,
                           String terminos, List<PremioDto> premios) {
    }

    public record TarjetaCliente(Programa programa, Lealtad.Saldo saldo,
                                 List<AdminLealtadResource.MovimientoDto> movimientos) {
    }

    public record Resumen(String negocioSlug, String negocioNombre, boolean activo, Lealtad.Saldo saldo) {
    }

    public record Canje(@NotNull(message = "Elige un premio.") Long recompensaId) {
    }

    @GET
    @Path("/negocios/{slug}/lealtad")
    @Transactional
    public Programa programa(@PathParam("slug") String slug) {
        Negocio n = Negocio.visiblePorSlug(slug, sesionCliente.esProbador())
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe ese negocio."));
        return programa(n);
    }

    @GET
    @Path("/clientes/yo/lealtad")
    @RolesAllowed(SesionCliente.ROL)
    @Transactional
    public List<Resumen> misTarjetas() {
        Cliente c = sesionCliente.cliente();
        List<Negocio> negocios = MovimientoLealtad.getEntityManager().createQuery(
                        "select distinct m.negocio from MovimientoLealtad m where m.cliente = ?1", Negocio.class)
                .setParameter(1, c).getResultList();
        return negocios.stream()
                .map(n -> new Resumen(n.slug, n.nombre, NegocioLealtad.de(n).activo, Lealtad.saldo(n, c)))
                .toList();
    }

    @GET
    @Path("/clientes/yo/lealtad/{slug}")
    @RolesAllowed(SesionCliente.ROL)
    @Transactional
    public TarjetaCliente miTarjeta(@PathParam("slug") String slug) {
        Cliente c = sesionCliente.cliente();
        Negocio n = Negocio.visiblePorSlug(slug, c.probador)
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe ese negocio."));
        return tarjeta(n, c);
    }

    /** El cliente pide un premio: se apartan sus puntos y el negocio lo entrega (o lo cancela y regresan). */
    @POST
    @Path("/clientes/yo/lealtad/{slug}/canjes")
    @RolesAllowed(SesionCliente.ROL)
    @Transactional
    public Response canjear(@PathParam("slug") String slug, @Valid @NotNull Canje k) {
        Cliente c = sesionCliente.cliente();
        Negocio n = Negocio.visiblePorSlug(slug, c.probador)
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe ese negocio."));
        // Un canje a la vez por negocio: así no se gastan dos veces los mismos puntos ni el último premio.
        NegocioLealtad cfg = NegocioLealtad.findById(n.id, LockModeType.PESSIMISTIC_WRITE);
        if (cfg == null || !cfg.daPuntos()) {
            throw Errores.de(Status.CONFLICT, "Este negocio no tiene canje de premios activo.");
        }
        Recompensa r = Recompensa.findById(k.recompensaId());
        if (r == null || !r.negocio.id.equals(n.id) || !r.activa) {
            throw Errores.de(Status.NOT_FOUND, "Ese premio ya no está disponible.");
        }
        if (r.agotada()) {
            throw Errores.de(Status.CONFLICT, "Se agotó " + r.nombre + ".");
        }
        Lealtad.Saldo s = Lealtad.saldo(n, c);
        if (s.puntos() < r.puntos) {
            throw Errores.de(Status.CONFLICT, "Te faltan " + (r.puntos - s.puntos()) + " puntos para " + r.nombre + ".");
        }
        if (r.existencias != null) {
            r.existencias--;
        }
        MovimientoLealtad m = new MovimientoLealtad();
        m.negocio = n;
        m.cliente = c;
        m.recompensa = r;
        m.tipo = MovimientoLealtad.CANJE;
        m.puntos = -r.puntos;
        m.estado = MovimientoLealtad.PENDIENTE;
        m.detalle = "Canje: " + r.nombre;
        m.creado = Instant.now();
        m.actualizado = m.creado;
        m.persist();
        Bitacora.anotar(c, n, AdminLealtadResource.ENTIDAD, m.id, "Pidió el premio " + r.nombre, r.puntos + " puntos");
        return Response.status(Status.CREATED).entity(tarjeta(n, c)).build();
    }

    private static Programa programa(Negocio n) {
        NegocioLealtad l = NegocioLealtad.de(n);
        List<PremioDto> premios = l.daPuntos()
                ? Recompensa.<Recompensa>list("negocio = ?1 and activa = true order by orden, puntos, id", n).stream()
                        .map(PremioDto::de).toList()
                : List.of();
        return new Programa(n.slug, n.nombre, l.activo, l.sellosActivo, l.sellosMeta, l.gratisTope, l.puntosActivo,
                l.pesosPorPunto, l.terminos, premios);
    }

    private static TarjetaCliente tarjeta(Negocio n, Cliente c) {
        AdminLealtadResource.Tarjeta t = AdminLealtadResource.tarjeta(n, c);
        return new TarjetaCliente(programa(n), t.saldo(), t.movimientos());
    }
}
