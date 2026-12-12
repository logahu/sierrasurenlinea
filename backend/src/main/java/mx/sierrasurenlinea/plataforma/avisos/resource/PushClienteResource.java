package mx.sierrasurenlinea.plataforma.avisos.resource;

import mx.sierrasurenlinea.plataforma.avisos.Notificador;
import mx.sierrasurenlinea.plataforma.avisos.PushCliente;
import mx.sierrasurenlinea.plataforma.avisos.Suscripcion;


import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.clientes.SesionCliente;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;

import java.time.Instant;
import java.util.Map;

/** Avisos push del cliente cuando cambia el estado de sus pedidos (antes en ClienteResource; mismas rutas). */
@Path("/api/clientes")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed(SesionCliente.ROL)
public class PushClienteResource {

    @Inject
    SesionCliente sesion;

    @Inject
    Notificador notificador;

    @GET
    @Path("/push/clave")
    public Map<String, String> clavePush() {
        sesion.cliente();
        return Map.of("clave", notificador.clavePublica());
    }

    /** Este celular quiere avisos cuando cambie el estado de sus pedidos. */
    @POST
    @Path("/push")
    @Transactional
    public void suscribir(@Valid @NotNull Suscripcion s) {
        Cliente c = sesion.cliente();
        PushCliente pc = PushCliente.<PushCliente>find("endpoint", s.endpoint()).firstResultOptional()
                .orElseGet(PushCliente::new);
        if (pc.id == null) {
            Bitacora.anotar(c, null, Bitacora.CLIENTE, c.id, "Activó los avisos en un dispositivo", null);
        }
        pc.cliente = c;
        pc.endpoint = s.endpoint();
        pc.p256dh = s.p256dh();
        pc.auth = s.auth();
        pc.creado = Instant.now();
        pc.persist();
    }

    @DELETE
    @Path("/push")
    @Transactional
    public void desuscribir(@Valid @NotNull Suscripcion s) {
        Cliente c = sesion.cliente();
        if (PushCliente.delete("endpoint = ?1 and cliente = ?2", s.endpoint(), c) > 0) {
            Bitacora.anotar(c, null, Bitacora.CLIENTE, c.id, "Desactivó los avisos en un dispositivo", null);
        }
    }
}
