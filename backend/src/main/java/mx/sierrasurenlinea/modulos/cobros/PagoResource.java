package mx.sierrasurenlinea.modulos.cobros;

import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response.Status;
import jakarta.ws.rs.core.UriInfo;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Página pública de un cobro (/pago/:token): qué se paga, cómo se puede pagar y en qué va. */
@Path("/api/pagos/{token}")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@PermitAll
public class PagoResource {

    @Inject
    Cobros cobros;

    @Inject
    MercadoPago mp;

    @ConfigProperty(name = "sierrasur.mp.permitir-simulacion", defaultValue = "false")
    boolean permitirSimulacion;

    @Context
    UriInfo uri;

    public record NegocioDelPago(String nombre, String slug, String whatsapp, String colorPrimario) {
    }

    public record PagoPublico(String tipo, String concepto, BigDecimal monto, String estado, String mpEstado,
                              String forma, Integer cuotas, boolean tarde, Instant vence, Instant pagado,
                              String cita, String folio, String cliente, String politica,
                              List<Cobros.Opcion> opciones, NegocioDelPago negocio, boolean simulado,
                              /** Ruta del sitio para volver (cobros de otros módulos), o null. */ String regreso) {
    }

    public record Pagar(@Min(1) @Max(24) int cuotas) {
    }

    public record Verificar(@NotNull String pagoId) {
    }

    public record Simular(@Min(1) @Max(24) int cuotas, String estado) {
    }

    public record IrAPagar(String url) {
    }

    @GET
    @Transactional
    public PagoPublico ver(@PathParam("token") String token) {
        return dto(buscar(token));
    }

    @POST
    @Path("/checkout")
    @Transactional
    public IrAPagar pagar(@PathParam("token") String token, @Valid @NotNull Pagar req) {
        Pago g = buscar(token);
        return new IrAPagar(cobros.checkout(g, req.cuotas(), cobros.api(uri.getBaseUri().toString())));
    }

    /** Al regresar de Mercado Pago (?payment_id=…): se consulta el pago y se actualiza el cobro. */
    @POST
    @Path("/verificacion")
    public PagoPublico verificar(@PathParam("token") String token, @Valid @NotNull Verificar req) {
        cobros.revisar(token, req.pagoId());
        return io.quarkus.narayana.jta.QuarkusTransaction.requiringNew().call(() -> dto(buscar(token)));
    }

    /** Solo desarrollo y pruebas (sin app de Mercado Pago): paga el cobro como si fuera en Mercado Pago. */
    @POST
    @Path("/simulacion")
    public PagoPublico simular(@PathParam("token") String token, @Valid @NotNull Simular req) {
        if (!mp.simulado() || !permitirSimulacion) {
            throw Errores.de(Status.NOT_FOUND, "No disponible.");
        }
        Pago g = io.quarkus.narayana.jta.QuarkusTransaction.requiringNew().call(() -> buscar(token));
        String estado = req.estado() == null ? "approved" : req.estado();
        String id = mp.simularPago(g.token, g.monto, req.cuotas(), estado, req.cuotas() > 1 ? "credit_card" : "debit_card");
        return verificar(token, new Verificar(id));
    }

    private static Pago buscar(String token) {
        return Pago.porToken(token).orElseThrow(() -> Errores.de(Status.NOT_FOUND, "Este enlace de pago no existe."));
    }

    private PagoPublico dto(Pago g) {
        Negocio n = g.negocio;
        NegocioCobro c = NegocioCobro.findById(n.id);
        String nombre = g.clienteNombre.trim().split("\\s+")[0];
        boolean pendiente = Pago.PENDIENTE.equals(g.estado) && g.vence.isAfter(Instant.now());
        return new PagoPublico(g.tipo, g.concepto, g.monto, pendiente || !Pago.PENDIENTE.equals(g.estado) ? g.estado : Pago.VENCIDO,
                g.mpEstado, g.forma, g.cuotas, g.tarde, g.vence, g.pagado,
                g.pedido == null ? null : g.pedido.cuando, g.pedido == null ? null : g.pedido.folio, nombre,
                c == null ? null : c.politica, pendiente ? cobros.opciones(g) : List.of(),
                new NegocioDelPago(n.nombre, n.slug, n.whatsapp, n.colorPrimario),
                mp.simulado() && permitirSimulacion, g.regreso);
    }
}
