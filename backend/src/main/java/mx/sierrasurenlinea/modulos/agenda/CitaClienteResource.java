package mx.sierrasurenlinea.modulos.agenda;

import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import mx.sierrasurenlinea.modulos.agenda.CitaDelCliente.CitaPublica;
import mx.sierrasurenlinea.modulos.agenda.CitaDelCliente.NuevoHorario;

/**
 * Página pública de una cita ({@code /cita/:token}): el enlace del recordatorio. Quien tiene el token
 * puede ver, confirmar, cambiar de horario o cancelar esa cita, sin iniciar sesión.
 */
@PermitAll
@Path("/api/citas/{token}")
@Produces(MediaType.APPLICATION_JSON)
public class CitaClienteResource {

    @Inject
    CitaDelCliente citas;

    @GET
    @Transactional
    public CitaPublica ver(@PathParam("token") String token) {
        return citas.detalle(token);
    }

    @POST
    @Path("/confirmacion")
    @Transactional
    public CitaPublica confirmar(@PathParam("token") String token) {
        return citas.confirmar(token);
    }

    @POST
    @Path("/cancelacion")
    @Transactional
    public CitaPublica cancelar(@PathParam("token") String token) {
        return citas.cancelar(token);
    }

    @PUT
    @Path("/horario")
    @Transactional
    public CitaPublica cambiar(@PathParam("token") String token, NuevoHorario h) {
        return citas.cambiar(token, h);
    }
}
