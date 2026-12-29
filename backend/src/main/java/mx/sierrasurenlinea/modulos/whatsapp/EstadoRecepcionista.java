package mx.sierrasurenlinea.modulos.whatsapp;

import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;
import mx.sierrasurenlinea.plataforma.avisos.PushSuscripcion;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.citas.CitasPorChat;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Qué le falta a la recepcionista de un negocio para trabajar. Revisa los datos de verdad (por ejemplo, que
 * haya horarios libres), no solo que se haya llenado un formulario.
 */
@ApplicationScoped
public class EstadoRecepcionista {

    public static final String SERVIDOR_META = "SERVIDOR_META";
    public static final String SERVIDOR_IA = "SERVIDOR_IA";
    public static final String NUMERO = "NUMERO";
    public static final String SERVICIOS = "SERVICIOS";
    public static final String EQUIPO = "EQUIPO";
    public static final String HORARIOS = "HORARIOS";
    public static final String DIRECCION = "DIRECCION";
    public static final String AVISOS = "AVISOS";
    public static final String MENSAJES = "MENSAJES";
    private static final int DIAS = 7;

    /** Un punto de la lista. Sin los obligatorios no conviene prenderla. */
    public record Punto(String clave, boolean listo, boolean obligatorio) {
    }

    @ConfigProperty(name = "sierrasur.whatsapp.app-secret")
    Optional<String> secretoApp;

    @ConfigProperty(name = "sierrasur.whatsapp.verify-token")
    Optional<String> tokenVerificacion;

    @Inject
    WhatsAppCliente cliente;

    @Inject
    RecepcionistaIA recepcionista;

    @Inject
    CitasPorChat citas;

    /** La lista del negocio, en el orden en que conviene resolverla. Abre sus propias transacciones. */
    public List<Punto> revisar(Long negocioId) {
        record Datos(String slug, boolean numero, boolean direccion, boolean avisos, boolean mensajes) {
        }
        Datos d = QuarkusTransaction.requiringNew().call(() -> {
            Negocio n = Negocio.findById(negocioId);
            return new Datos(n.slug, WhatsAppConfig.phoneNumberIdDe(n) != null, ProcesadorWebhook.direccion(n) != null,
                    PushSuscripcion.count("usuario.activo = true and usuario.negocio.id = ?1 and usuario.rol = 'ENCARGADO'", negocioId) > 0,
                    WaConversacion.count("negocio.id = ?1 and ultimoEntrante is not null", negocioId) > 0);
        });
        boolean servicios = false;
        boolean equipo = false;
        boolean horarios = false;
        try {
            List<CitasPorChat.Servicio> lista = citas.servicios(d.slug());
            servicios = !lista.isEmpty();
            equipo = !citas.profesionales(d.slug()).isEmpty();
            horarios = servicios && equipo && citas.disponibilidad(d.slug(), List.of(lista.get(0).id()), null, DIAS, null)
                    .dias().stream().anyMatch(x -> !x.horarios().isEmpty());
        } catch (WebApplicationException e) {
            // Sin agenda en línea: quedan pendientes.
        }
        List<Punto> r = new ArrayList<>();
        r.add(new Punto(SERVICIOS, servicios, true));
        r.add(new Punto(EQUIPO, equipo, true));
        r.add(new Punto(HORARIOS, horarios, true));
        r.add(new Punto(DIRECCION, d.direccion(), false));
        r.add(new Punto(AVISOS, d.avisos(), true));
        r.add(new Punto(SERVIDOR_META, !cliente.simulado() && puesto(secretoApp) && puesto(tokenVerificacion), true));
        r.add(new Punto(SERVIDOR_IA, recepcionista.conIA(), true));
        r.add(new Punto(NUMERO, d.numero(), true));
        r.add(new Punto(MENSAJES, d.mensajes(), false));
        return r;
    }

    private static boolean puesto(Optional<String> v) {
        return v.map(x -> !x.isBlank()).orElse(false);
    }
}
