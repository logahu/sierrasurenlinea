package mx.sierrasurenlinea.plataforma.clientes.resource;

import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.clientes.ClienteDto;
import mx.sierrasurenlinea.plataforma.clientes.DatosDeCliente;
import mx.sierrasurenlinea.plataforma.clientes.SesionCliente;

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
import io.quarkus.arc.All;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Los datos son del cliente: los descarga, decide si recibe promociones y borra su cuenta,
 * todo desde «Mi cuenta» (reglas 3, 4 y 6 del checklist legal de SSL).
 *
 * <p>Lo que guarda cada módulo (pedidos, lealtad, viajes, pagos…) lo aportan sus beans
 * {@link DatosDeCliente}; aquí solo se juntan.
 */
@Path("/api/clientes")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed(SesionCliente.ROL)
public class MisDatosResource {

    /** Texto con que quedan los datos personales de una cuenta borrada. */
    static final String ELIMINADO = DatosDeCliente.ELIMINADO;

    @Inject
    SesionCliente sesion;

    @Inject
    @All
    List<DatosDeCliente> modulos;

    @Inject
    Avatares avatares;

    public record Promociones(boolean acepta) {
    }

    public record Baja(@NotBlank(message = "Escribe tu contraseña para confirmar.") String contrasena) {
    }

    public record Consentimientos(Instant privacidadAceptada, String privacidadVersion, Instant terminosAceptados,
                                  String terminosVersion, boolean aceptaPromociones, Instant promocionesCambio) {
    }

    /** Todo lo que guardamos de mí, en un archivo que puedo descargar. */
    @GET
    @Path("/yo/datos")
    public Response descargar() {
        Cliente c = sesion.cliente();
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("generado", Instant.now());
        datos.put("cuenta", ClienteDto.de(c));
        datos.put("origen", c.origen);
        datos.put("consentimientos", consentimientos(c));
        modulos.stream().filter(m -> m.clave() != null)
                .sorted(Comparator.comparingInt(DatosDeCliente::orden))
                .forEach(m -> datos.put(m.clave(), m.exportar(c)));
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
        modulos.forEach(m -> m.antesDeBorrar(c));
        anonimizar(c);
        return Response.noContent().build();
    }

    private void anonimizar(Cliente c) {
        modulos.forEach(m -> m.anonimizar(c));
        var em = Cliente.getEntityManager();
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
