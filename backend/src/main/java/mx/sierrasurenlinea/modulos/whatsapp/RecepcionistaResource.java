package mx.sierrasurenlinea.modulos.whatsapp;

import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;

import java.util.List;
import java.util.Objects;

/**
 * La pantalla «Recepcionista de WhatsApp» de un negocio: cómo habla, sus reglas y qué falta para usarla. El
 * encargado cambia el trato y las reglas; el número lo conecta solo el administrador ({@link AdminWhatsAppResource}).
 */
@Path("/api/admin/negocios/{slug}/recepcionista")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({Rol.DUENO, Rol.ENCARGADO})
public class RecepcionistaResource {

    @Inject
    SesionActual sesion;

    @Inject
    EstadoRecepcionista estado;

    @Inject
    WhatsAppCliente cliente;

    public record Configuracion(boolean prendida, String phoneNumberId, String trato, String reglas,
                                List<EstadoRecepcionista.Punto> puntos) {
    }

    public record Cambio(
            @NotNull @Pattern(regexp = "TU|USTED", message = "Elige cómo le habla a tus clientes.") String trato,
            @Size(max = RecepcionistaConfig.MAX_REGLAS, message = "Las reglas no pueden pasar de 1,500 letras.") String reglas) {
    }

    /** Cómo se llama el número en Meta. */
    public record PruebaNumero(String telefono, String nombre) {
    }

    @GET
    public Configuracion ver(@PathParam("slug") String slug) {
        return configuracion(sesion.alEntrar(() -> sesion.negocioEditable(slug).id));
    }

    @PUT
    public Configuracion guardar(@PathParam("slug") String slug, @Valid @NotNull Cambio c) {
        String reglas = c.reglas() == null || c.reglas().isBlank() ? null : c.reglas().strip();
        Long id = sesion.alEntrar(() -> {
            Negocio n = sesion.negocioEditable(slug);
            RecepcionistaConfig r = RecepcionistaConfig.de(n);
            if (!Objects.equals(r.trato, c.trato()) || !Objects.equals(r.reglas, reglas)) {
                r.trato = c.trato();
                r.reglas = reglas;
                r.persist();
                Bitacora.anotar(sesion.usuario(), n, Bitacora.NEGOCIO, n.id,
                        "Cambió cómo habla la recepcionista de WhatsApp de " + n.nombre, null);
            }
            return n.id;
        });
        return configuracion(id);
    }

    /** Pregunta a Meta por el número conectado, para saber si el servidor tiene permiso de usarlo. */
    @POST
    @Path("/prueba-numero")
    @RolesAllowed(Rol.DUENO)
    public PruebaNumero probar(@PathParam("slug") String slug) {
        String numero = sesion.alEntrar(() -> WhatsAppConfig.phoneNumberIdDe(sesion.negocioEditable(slug)));
        if (numero == null) {
            throw Errores.de(Status.CONFLICT, "Primero guarda el Phone number ID.");
        }
        if (cliente.simulado()) {
            throw Errores.de(Status.CONFLICT, "Falta WHATSAPP_TOKEN en el servidor; sin él no se puede preguntar a Meta.");
        }
        try {
            WhatsAppCliente.Numero n = cliente.consultar(numero);
            return new PruebaNumero(n.telefono(), n.nombre());
        } catch (WhatsAppCliente.ErrorWhatsApp e) {
            throw Errores.de(Status.BAD_GATEWAY, "Meta no aceptó el número: " + e.getMessage());
        }
    }

    private Configuracion configuracion(Long negocioId) {
        List<EstadoRecepcionista.Punto> puntos = estado.revisar(negocioId);
        return QuarkusTransaction.requiringNew().call(() -> {
            Negocio n = Negocio.findById(negocioId);
            RecepcionistaConfig r = RecepcionistaConfig.de(n);
            return new Configuracion(n.tieneModulo(Modulo.WHATSAPP), WhatsAppConfig.phoneNumberIdDe(n), r.trato, r.reglas, puntos);
        });
    }
}
