package mx.sierrasurenlinea.modulos.lealtad;

import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.SesionCliente;

/** Lo que ofrece el programa de lealtad de un negocio (público, sin datos de nadie). */
@Path("/api/negocios/{slug}/lealtad")
@Produces(MediaType.APPLICATION_JSON)
public class ProgramaLealtadResource {

    @Inject
    SesionCliente sesionCliente;

    @GET
    @Transactional
    public LealtadClienteResource.Programa programa(@PathParam("slug") String slug) {
        Negocio n = Negocio.visiblePorSlug(slug, sesionCliente.esProbador())
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe ese negocio."));
        return LealtadClienteResource.programa(n);
    }
}
