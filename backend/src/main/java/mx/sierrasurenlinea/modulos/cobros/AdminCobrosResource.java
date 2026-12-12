package mx.sierrasurenlinea.modulos.cobros;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import jakarta.ws.rs.core.UriInfo;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Cobros en línea de un negocio, desde el panel: conectar su cuenta de Mercado Pago, anticipo de citas,
 * meses sin intereses, enlaces de pago y la lista de pagos. Lo usan el administrador y el encargado.
 */
@Path("/api/admin/negocios/{slug}/cobros")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({Rol.DUENO, Rol.ENCARGADO})
public class AdminCobrosResource {

    static final String ENTIDAD = "PAGO";

    @Inject
    SesionActual sesion;

    @Inject
    Cobros cobros;

    @Inject
    MercadoPago mp;

    @Inject
    Cifrado cifrado;

    @Context
    UriInfo uri;

    public record Configuracion(boolean disponible, boolean simulado, boolean conectado, String cuenta,
                                boolean anticipoActivo, BigDecimal anticipoMonto, int anticipoMinutos,
                                boolean msiActivo, BigDecimal msiMinimo, List<Integer> msiPlazos, String politica) {
    }

    public record EdicionConfiguracion(
            boolean anticipoActivo,
            @DecimalMin(value = "10", message = "El anticipo mínimo es de $10.")
            @DecimalMax(value = "100000", message = "El anticipo es demasiado alto.") BigDecimal anticipoMonto,
            @Min(value = 10, message = "Da al menos 10 minutos para pagar.")
            @Max(value = 120, message = "Máximo 2 horas para pagar.") int anticipoMinutos,
            boolean msiActivo,
            @DecimalMin(value = "0", message = "El monto mínimo no puede ser negativo.")
            @DecimalMax(value = "1000000", message = "El monto mínimo es demasiado alto.") BigDecimal msiMinimo,
            @Size(max = 4) List<Integer> msiPlazos,
            @Size(max = 600, message = "Máximo 600 letras.") String politica) {
    }

    public record Conexion(String url) {
    }

    public record PagoDto(Long id, String token, String tipo, String concepto, BigDecimal monto, String clienteNombre,
                          String clienteTelefono, String estado, String forma, Integer cuotas, boolean tarde,
                          boolean prueba, Instant creado, Instant pagado, Instant vence, String folio, String enlace) {
    }

    public record NuevoCobro(
            @NotBlank(message = "Escribe el nombre del cliente.") @Size(max = 80) String clienteNombre,
            String clienteTelefono,
            @NotBlank(message = "Escribe el concepto.") @Size(max = 160, message = "Máximo 160 letras.") String concepto,
            @NotNull(message = "Escribe el monto.")
            @DecimalMin(value = "10", message = "El monto mínimo es de $10.")
            @DecimalMax(value = "500000", message = "El monto es demasiado alto.") BigDecimal monto,
            boolean soloUnPago) {
    }

    // ---------------------------------------------------------------- Configuración

    @GET
    @Path("/configuracion")
    @Transactional
    public Configuracion configuracion(@PathParam("slug") String slug) {
        Negocio n = sesion.negocioEditable(slug);
        NegocioCobro c = NegocioCobro.findById(n.id);
        return dto(c);
    }

    @PUT
    @Path("/configuracion")
    @Transactional
    public Configuracion guardar(@PathParam("slug") String slug, @Valid @NotNull EdicionConfiguracion e) {
        Negocio n = sesion.negocioEditable(slug);
        if (e.anticipoActivo() && e.anticipoMonto() == null) {
            throw Errores.de(Status.BAD_REQUEST, "Escribe el monto del anticipo.");
        }
        List<Integer> plazos = e.msiPlazos() == null ? List.of() : e.msiPlazos();
        if (e.msiActivo() && plazos.stream().noneMatch(NegocioCobro.PLAZOS::contains)) {
            throw Errores.de(Status.BAD_REQUEST, "Elige al menos un plazo de meses sin intereses.");
        }
        NegocioCobro c = NegocioCobro.deOCrear(n);
        String antes = resumen(c);
        c.anticipoActivo = e.anticipoActivo();
        if (e.anticipoMonto() != null) {
            c.anticipoMonto = e.anticipoMonto();
        }
        c.anticipoMinutos = e.anticipoMinutos();
        c.msiActivo = e.msiActivo();
        c.msiMinimo = e.msiMinimo();
        if (!plazos.isEmpty()) {
            c.msiPlazos = NegocioCobro.plazosTexto(plazos);
        }
        String politica = e.politica() == null ? null : e.politica().trim();
        c.politica = politica == null || politica.isEmpty() ? null : politica;
        c.actualizado = Instant.now();
        String despues = resumen(c);
        if (!antes.equals(despues)) {
            Bitacora.anotar(sesion.usuario(), n, Bitacora.NEGOCIO, n.id, "Cambió los cobros en línea", despues);
        }
        return dto(c);
    }

    private static String resumen(NegocioCobro c) {
        return "Anticipo: " + (c.anticipoActivo ? "$" + Cobros.pesos(c.anticipoMonto == null ? BigDecimal.ZERO : c.anticipoMonto)
                + " (" + c.anticipoMinutos + " min)" : "no")
                + " · Meses sin intereses: " + (c.msiActivo ? c.msiPlazos.replace(",", ", ") + " meses"
                + (c.msiMinimo == null ? "" : " desde $" + Cobros.pesos(c.msiMinimo)) : "no");
    }

    private Configuracion dto(NegocioCobro c) {
        boolean disponible = cobros.disponible();
        if (c == null) {
            return new Configuracion(disponible, cobros.simulado(), false, null, false, null, 20, false, null,
                    List.of(3, 6), null);
        }
        return new Configuracion(disponible, cobros.simulado(), c.conectado(), c.mpCuenta, c.anticipoActivo,
                c.anticipoMonto, c.anticipoMinutos, c.msiActivo, c.msiMinimo, c.plazos(), c.politica);
    }

    // ---------------------------------------------------------------- Cuenta de Mercado Pago

    /** A dónde mandar al usuario para que autorice su cuenta; Mercado Pago regresa a /api/mercadopago/oauth. */
    @POST
    @Path("/conexion")
    @Transactional
    public Conexion conectar(@PathParam("slug") String slug) {
        Negocio n = sesion.negocioEditable(slug);
        if (!cobros.disponible()) {
            throw Errores.de(Status.SERVICE_UNAVAILABLE, "Los cobros en línea todavía no están configurados en el servidor.");
        }
        long vence = Instant.now().plusSeconds(15 * 60).getEpochSecond();
        String state = cifrado.firmar(n.slug + "~" + sesion.usuario().id + "~" + vence);
        return new Conexion(mp.urlAutorizacion(state, MercadoPagoResource.redirect(cobros, uri)));
    }

    @DELETE
    @Path("/conexion")
    @Transactional
    public Configuracion desconectar(@PathParam("slug") String slug) {
        Negocio n = sesion.negocioEditable(slug);
        NegocioCobro c = NegocioCobro.findById(n.id);
        if (c != null && c.conectado()) {
            String cuenta = c.mpCuenta;
            cobros.desconectar(c);
            c.anticipoActivo = false;
            Bitacora.anotar(sesion.usuario(), n, Bitacora.NEGOCIO, n.id, "Desconectó Mercado Pago", cuenta);
        }
        return dto(c);
    }

    // ---------------------------------------------------------------- Pagos

    @GET
    @Path("/pagos")
    @Transactional
    public List<PagoDto> pagos(@PathParam("slug") String slug, @QueryParam("estado") String estado) {
        Negocio n = sesion.negocioEditable(slug);
        List<Pago> lista = estado == null || estado.isBlank()
                ? Pago.list("negocio = ?1 order by creado desc", n)
                : Pago.list("negocio = ?1 and estado = ?2 order by creado desc", n, estado);
        return lista.stream().limit(200).map(this::dto).toList();
    }

    @POST
    @Path("/pagos")
    @Transactional
    public Response cobrar(@PathParam("slug") String slug, @Valid @NotNull NuevoCobro req) {
        Negocio n = sesion.negocioEditable(slug);
        NegocioCobro c = NegocioCobro.findById(n.id);
        if (c == null || !c.conectado()) {
            throw Errores.de(Status.CONFLICT, "Primero conecta la cuenta de Mercado Pago del negocio.");
        }
        String tel = null;
        if (req.clienteTelefono() != null && !req.clienteTelefono().isBlank()) {
            tel = Cliente.normalizarTelefono(req.clienteTelefono());
            if (tel == null) {
                throw Errores.de(Status.BAD_REQUEST, "El WhatsApp debe tener 10 dígitos.");
            }
        }
        Pago g = cobros.crearTratamiento(n, req.concepto().trim(), req.monto(), req.clienteNombre().trim(), tel,
                req.soloUnPago());
        Usuario u = sesion.usuario();
        Bitacora.anotar(u, n, ENTIDAD, g.id, "Creó un cobro de $" + Cobros.pesos(g.monto),
                g.concepto + " · " + g.clienteNombre);
        return Response.status(Status.CREATED).entity(dto(g)).build();
    }

    @POST
    @Path("/pagos/{id}/cancelacion")
    @Transactional
    public PagoDto cancelar(@PathParam("slug") String slug, @PathParam("id") Long id) {
        Negocio n = sesion.negocioEditable(slug);
        Pago g = delNegocio(n, id);
        if (!Pago.PENDIENTE.equals(g.estado) || Pago.ANTICIPO.equals(g.tipo)) {
            throw Errores.de(Status.CONFLICT, "Solo se cancelan enlaces de pago que siguen pendientes.");
        }
        g.estado = Pago.CANCELADO;
        g.actualizado = Instant.now();
        Bitacora.anotar(sesion.usuario(), n, ENTIDAD, g.id, "Canceló un enlace de pago", g.concepto);
        return dto(g);
    }

    @POST
    @Path("/pagos/{id}/reembolso")
    @Transactional
    public PagoDto reembolsar(@PathParam("slug") String slug, @PathParam("id") Long id) {
        Negocio n = sesion.negocioEditable(slug);
        Pago g = delNegocio(n, id);
        if (!Pago.APROBADO.equals(g.estado) || g.mpPagoId == null) {
            throw Errores.de(Status.CONFLICT, "Solo se reembolsan pagos aprobados.");
        }
        NegocioCobro c = NegocioCobro.findById(n.id);
        try {
            mp.reembolsar(cobros.tokenDe(c), g.mpPagoId);
        } catch (MercadoPago.ErrorMercadoPago e) {
            throw Errores.de(Status.BAD_GATEWAY, "Mercado Pago no hizo el reembolso: " + e.getMessage());
        }
        g.estado = Pago.REEMBOLSADO;
        g.actualizado = Instant.now();
        Bitacora.anotar(sesion.usuario(), n, ENTIDAD, g.id, "Reembolsó $" + Cobros.pesos(g.monto),
                g.concepto + " · " + g.clienteNombre);
        return dto(g);
    }

    private static Pago delNegocio(Negocio n, Long id) {
        Pago g = Pago.findById(id);
        if (g == null || !g.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese cobro.");
        }
        return g;
    }

    PagoDto dto(Pago g) {
        return new PagoDto(g.id, g.token, g.tipo, g.concepto, g.monto, g.clienteNombre, g.clienteTelefono, g.estado,
                g.forma, g.cuotas, g.tarde, g.prueba, g.creado, g.pagado, g.vence,
                g.pedido == null ? null : g.pedido.folio, cobros.sitio() + "/pago/" + g.token);
    }
}
