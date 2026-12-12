package mx.sierrasurenlinea.modulos.cobros;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import org.jboss.logging.Logger;

import java.net.URI;
import java.time.Instant;

/**
 * Lo que llega de Mercado Pago: el regreso de la autorización de la cuenta de un negocio (OAuth) y los
 * avisos de pago. Los avisos solo sirven de pista: el pago se vuelve a consultar con el token del negocio.
 */
@Path("/api/mercadopago")
@PermitAll
public class MercadoPagoResource {

    private static final Logger LOG = Logger.getLogger(MercadoPagoResource.class);

    @Inject
    Cobros cobros;

    @Inject
    MercadoPago mp;

    @Inject
    Cifrado cifrado;

    @Inject
    ObjectMapper json;

    @Context
    UriInfo uri;

    static String redirect(Cobros cobros, UriInfo uri) {
        return cobros.api(uri.getBaseUri().toString()) + "/api/mercadopago/oauth";
    }

    /** Regreso de la autorización: se guardan los tokens y se vuelve al panel del negocio. */
    @GET
    @Path("/oauth")
    public Response autorizado(@QueryParam("code") String code, @QueryParam("state") String state,
                               @QueryParam("error") String error) {
        String[] datos = cifrado.listo() ? cifrado.verificar(state).map(s -> s.split("~")).orElse(null) : null;
        if (datos == null || datos.length != 3 || Long.parseLong(datos[2]) < Instant.now().getEpochSecond()) {
            return volver(null, "invalido");
        }
        String slug = datos[0];
        if (error != null || code == null || code.isBlank()) {
            return volver(slug, "cancelado");
        }
        try {
            MercadoPago.Tokens t = mp.intercambiarCodigo(code, redirect(cobros, uri));
            String cuenta = mp.cuenta(t.accessToken());
            boolean ok = QuarkusTransaction.requiringNew().call(() -> {
                Negocio n = Negocio.porSlug(slug).orElse(null);
                Usuario u = Usuario.findById(Long.valueOf(datos[1]));
                if (n == null || u == null || !u.activo || !u.puedeEditar(n)) {
                    return false;
                }
                NegocioCobro c = NegocioCobro.deOCrear(n);
                cobros.guardarTokens(c, t);
                c.mpCuenta = cuenta;
                c.conectado = Instant.now();
                Bitacora.anotar(u, n, Bitacora.NEGOCIO, n.id, "Conectó Mercado Pago", cuenta);
                return true;
            });
            return volver(slug, ok ? "conectado" : "invalido");
        } catch (MercadoPago.ErrorMercadoPago e) {
            LOG.warnf("No se pudo conectar Mercado Pago del negocio %s: %s", slug, e.getMessage());
            return volver(slug, "error");
        }
    }

    private Response volver(String slug, String resultado) {
        String destino = cobros.sitio() + (slug == null ? "/admin" : "/admin/negocios/" + slug + "/cobros/configuracion")
                + "?mp=" + resultado;
        return Response.seeOther(URI.create(destino)).build();
    }

    /**
     * Aviso de Mercado Pago (notification_url de la preferencia). Llega como ?data.id=…&type=payment,
     * ?id=…&topic=payment o con el id en el cuerpo. Siempre se contesta 200 para que no reintente sin fin.
     */
    @POST
    @Path("/aviso/{token}")
    @Consumes(MediaType.WILDCARD)
    public Response aviso(@PathParam("token") String token, @QueryParam("data.id") String dataId,
                          @QueryParam("id") String id, @QueryParam("type") String type,
                          @QueryParam("topic") String topic, String cuerpo) {
        String pagoId = dataId != null ? dataId : ("payment".equals(topic) ? id : null);
        String tipo = type != null ? type : topic;
        if (pagoId == null && cuerpo != null && !cuerpo.isBlank()) {
            try {
                JsonNode raiz = json.readTree(cuerpo);
                tipo = raiz.path("type").asText(raiz.path("topic").asText(tipo));
                pagoId = raiz.path("data").path("id").asText(null);
            } catch (Exception e) {
                // cuerpo que no es JSON: se ignora
            }
        }
        if (pagoId != null && (tipo == null || "payment".equals(tipo))) {
            cobros.revisar(token, pagoId);
        }
        return Response.ok().build();
    }
}
