package mx.sierrasurenlinea.modulos.taxis;

import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.SesionCliente;
import mx.sierrasurenlinea.plataforma.comun.Errores;

/** El recargo nocturno del sitio, para mostrarlo junto a sus tarifas (público, también sin cuenta). */
@Path("/api/negocios/{slug}/taxis/nocturno")
@Produces(MediaType.APPLICATION_JSON)
public class TarifaNocturnaResource {

    @Inject
    SesionCliente sesionCliente;

    @GET
    @Transactional
    public TaxiDtos.Nocturno nocturno(@PathParam("slug") String slug) {
        Negocio n = Negocio.visiblePorSlug(slug, sesionCliente.esProbador())
                .filter(x -> x.tieneModulo(Modulo.TAXIS))
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe ese sitio."));
        return TaxiDtos.Nocturno.de(TaxiSitio.findById(n.id));
    }
}
