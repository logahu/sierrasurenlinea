package mx.turamohoy.agenda;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import mx.turamohoy.clientes.AccesoCliente;
import mx.turamohoy.clientes.Cliente;
import mx.turamohoy.clientes.ClienteResource;
import mx.turamohoy.clientes.Clientes;
import mx.turamohoy.recepcion.ContextoConversacion;
import mx.turamohoy.recepcion.HerramientasRecepcion;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Enlaces de acceso de un solo uso que manda la recepcionista por WhatsApp (fase 3). */
@QuarkusTest
class EnlaceAccesoTest {

    private static final Pattern URL = Pattern.compile("https://sitio\\.prueba/cuenta/acceso/([A-Za-z0-9_-]{43})");

    @Inject
    HerramientasRecepcion herramientas;

    @Inject
    ContextoConversacion contexto;

    /** Un cliente como los que registra la recepcionista: sin contraseña. */
    private static String clienteDeWhatsApp() {
        String tel = Clientes.telefonoNuevo();
        QuarkusTransaction.requiringNew().run(() -> {
            Cliente c = new Cliente();
            c.nombre = "Lucía WhatsApp";
            c.telefono = tel;
            c.origen = "WHATSAPP";
            c.privacidadAceptada = Instant.now();
            c.privacidadVersion = ClienteResource.VERSION_PRIVACIDAD;
            c.creado = Instant.now();
            c.persist();
        });
        return tel;
    }

    private String enlace(String telefono) {
        return contexto.con(new ContextoConversacion.Datos(null, "estudio-melgarejo", telefono), herramientas::enlaceAcceso);
    }

    private static String token(String respuesta) {
        Matcher m = URL.matcher(respuesta);
        assertTrue(m.find(), respuesta);
        return m.group(1);
    }

    private static io.restassured.response.ValidatableResponse acceder(String token) {
        return given().contentType(ContentType.JSON).body(Map.of("token", token)).when().post("/api/clientes/acceso").then();
    }

    @Test
    void elEnlaceDaUnaSesionUnaSolaVez() {
        String tel = clienteDeWhatsApp();
        String r = enlace("521" + tel);
        assertTrue(r.startsWith("Enlace (vale 15 minutos, un solo uso): https://sitio.prueba/cuenta/acceso/"), r);
        assertTrue(r.contains("crear una contraseña"), "Sin contraseña: se le sugiere crearla");
        String token = token(r);

        String sesion = acceder(token).statusCode(200).body("token", notNullValue())
                .body("cliente.telefono", equalTo(tel)).extract().path("token");
        given().auth().oauth2(sesion).when().get("/api/clientes/yo").then().statusCode(200).body("telefono", equalTo(tel));

        // No se guarda el token, solo su hash; y no sirve dos veces.
        QuarkusTransaction.requiringNew().run(() -> assertEquals(0, AccesoCliente.count("tokenHash", token)));
        acceder(token).statusCode(410).body("mensaje", containsString("Pídele otro"));
    }

    @Test
    void caducaYNoAceptaTokensInventados() {
        String tel = clienteDeWhatsApp();
        String token = token(enlace(tel));
        QuarkusTransaction.requiringNew().run(() -> AccesoCliente.<AccesoCliente>list("cliente", Cliente.porTelefono(tel).orElseThrow())
                .forEach(a -> a.expira = Instant.now().minusSeconds(1)));
        acceder(token).statusCode(410);
        acceder("a".repeat(43)).statusCode(410);
        acceder("corto").statusCode(410);
        given().contentType(ContentType.JSON).body(Map.of("token", "")).when().post("/api/clientes/acceso").then().statusCode(400);
    }

    @Test
    void soloParaClientesYConLimitePorHora() {
        assertTrue(enlace(Clientes.telefonoNuevo()).startsWith("El cliente todavía no está registrado"));

        String tel = clienteDeWhatsApp();
        for (int i = 0; i < 3; i++) {
            token(enlace(tel));
        }
        assertTrue(enlace(tel).startsWith("Ya se mandaron varios enlaces"));
    }
}
