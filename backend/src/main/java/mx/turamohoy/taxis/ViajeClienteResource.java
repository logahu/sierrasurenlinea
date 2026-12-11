package mx.turamohoy.taxis;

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
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import mx.turamohoy.admin.Errores;
import mx.turamohoy.catalogo.model.Negocio;
import mx.turamohoy.clientes.Cliente;
import mx.turamohoy.clientes.SesionCliente;
import mx.turamohoy.pedidos.LimitePedidos;

import java.util.List;

/**
 * El pasajero (cliente con cuenta): pide un taxi a un sitio, sigue su viaje, le escribe al chofer
 * y puede cancelar antes de subir.
 */
@Path("/api/clientes/taxis")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed(SesionCliente.ROL)
public class ViajeClienteResource {

    @Inject
    SesionCliente sesion;

    @Inject
    Viajes viajes;

    @Inject
    LimitePedidos limite;

    @POST
    @Path("/sitios/{slug}/viajes")
    @Transactional
    public Response pedir(@PathParam("slug") String slug, @Valid @NotNull Viajes.Solicitud s) {
        Cliente c = sesion.cliente();
        if (!limite.permitir("taxi-cliente-" + c.id)) {
            throw Errores.de(429, "Pediste muchos viajes seguidos. Espera unos minutos o llama a la base.");
        }
        Negocio n = Negocio.visiblePorSlug(slug, c.probador)
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe ese sitio."));
        Viaje v = viajes.pedir(c, n, s);
        return Response.status(Status.CREATED).entity(Viajes.dto(v, true)).build();
    }

    /**
     * Cuántos taxis libres hay ahora y, si el pasajero dio su ubicación, a cuántos minutos está el
     * más cercano. No dice dónde están.
     */
    public record Espera(int libres, Integer minutos, Double distanciaKm) {
    }

    @GET
    @Path("/sitios/{slug}/espera")
    @Transactional
    public Espera espera(@PathParam("slug") String slug, @jakarta.ws.rs.QueryParam("lat") Double lat,
                         @jakarta.ws.rs.QueryParam("lng") Double lng) {
        Cliente c = sesion.cliente();
        Negocio n = Negocio.visiblePorSlug(slug, c.probador)
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe ese sitio."));
        return Viajes.espera(n, mx.turamohoy.pedidos.Ubicacion.de(lat, lng));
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
     * Taxis libres en el mapa, en ubicación aproximada, de los sitios donde el administrador lo activó.
     * {@code sitio} filtra a uno; sin él salen todos.
     */
    @GET
    @Path("/disponibles")
    @Transactional
    public Disponibles disponibles(@jakarta.ws.rs.QueryParam("sitio") String sitio) {
        return Viajes.disponibles(sesion.cliente().probador, sitio);
    }

    /** Mi viaje en curso (o 204 si no tengo). */
    @GET
    @Path("/viajes/activo")
    @Transactional
    public Response activo() {
        viajes.procesarProgramados(java.time.Instant.now());
        return Viaje.<Viaje>find("pedido.cliente = ?1 and estado in ?2 order by creado desc", sesion.cliente(), Viaje.ACTIVOS)
                .firstResultOptional()
                .map(v -> Response.ok(Viajes.dto(v, true)).build())
                .orElseGet(() -> Response.noContent().build());
    }

    /** Mis viajes programados que todavía esperan su hora. */
    @GET
    @Path("/viajes/programados")
    @Transactional
    public java.util.List<Viajes.ViajeDto> programados() {
        return Viaje.<Viaje>list("pedido.cliente = ?1 and estado = ?2 order by programadoPara", sesion.cliente(), Viaje.PROGRAMADO)
                .stream().map(v -> Viajes.dto(v, true)).toList();
    }

    @GET
    @Path("/viajes/{id}")
    @Transactional
    public Viajes.ViajeDto ver(@PathParam("id") Long id) {
        return Viajes.dto(mio(id, false), true);
    }

    @POST
    @Path("/viajes/{id}/cancelar")
    @Transactional
    public Viajes.ViajeDto cancelar(@PathParam("id") Long id, Viajes.Motivo m) {
        Viaje v = mio(id, true);
        viajes.cancelar(v, MensajeViaje.PASAJERO, m == null ? null : m.motivo(), null, sesion.cliente());
        return Viajes.dto(v, true);
    }

    @POST
    @Path("/viajes/{id}/mensajes")
    @Transactional
    public Viajes.ViajeDto mensaje(@PathParam("id") Long id, @Valid @NotNull Viajes.Texto t) {
        Viaje v = mio(id, false);
        viajes.mensaje(v, MensajeViaje.PASAJERO, t.texto());
        return Viajes.dto(v, true);
    }

    private Viaje mio(Long id, boolean bloquear) {
        Viaje v = bloquear ? Viajes.paraCambiar(id) : Viaje.findById(id);
        Cliente c = sesion.cliente();
        if (v == null || v.pedido.cliente == null || !v.pedido.cliente.id.equals(c.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese viaje.");
        }
        return v;
    }
}
