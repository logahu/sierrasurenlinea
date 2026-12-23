package mx.sierrasurenlinea.modulos.agenda;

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
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import mx.sierrasurenlinea.modulos.agenda.CitasDelPanel.Horarios;
import mx.sierrasurenlinea.modulos.agenda.CitasDelPanel.NuevaCita;
import mx.sierrasurenlinea.modulos.agenda.CitasDelPanel.Servicio;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;

import java.util.List;

/** «＋ Nueva cita» en la agenda del panel: solo el encargado del negocio o el administrador. */
@Path("/api/admin/nueva-cita/{slug}")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({Rol.DUENO, Rol.ENCARGADO})
public class NuevaCitaResource {

    @Inject
    SesionActual sesion;

    @Inject
    CitasDelPanel citas;

    @GET
    @Path("/servicios")
    @Transactional
    public List<Servicio> servicios(@PathParam("slug") String slug) {
        return citas.servicios(sesion.negocioEditable(slug));
    }

    /** Horas libres un día para estos servicios ({@code servicios=1&servicios=2}); sin empleado = cualquiera. */
    @GET
    @Path("/horarios")
    @Transactional
    public Horarios horarios(@PathParam("slug") String slug, @QueryParam("servicios") List<Long> servicios,
                             @QueryParam("fecha") String fecha, @QueryParam("empleado") Long empleado) {
        return citas.horarios(sesion.negocioEditable(slug), servicios, fecha, empleado);
    }

    @POST
    @Transactional
    public Response crear(@PathParam("slug") String slug, @Valid @NotNull NuevaCita c) {
        return Response.status(Response.Status.CREATED)
                .entity(citas.crear(sesion.negocioEditable(slug), c, sesion.usuario())).build();
    }
}
