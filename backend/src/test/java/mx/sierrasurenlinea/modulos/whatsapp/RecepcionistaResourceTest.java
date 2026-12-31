package mx.sierrasurenlinea.modulos.whatsapp;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Pantalla de la recepcionista: trato, reglas, lista de lo que falta y borrado de los chats con la cuenta. */
@QuarkusTest
class RecepcionistaResourceTest {

    private static final String SLUG = "estudio-melgarejo";
    private static final String BASE = "/api/admin/negocios/" + SLUG;
    private static final String RUTA = BASE + "/recepcionista";

    private static RequestSpecification dueno() {
        return given().auth().oauth2(Sesiones.dueno()).contentType(ContentType.JSON);
    }

    private static Map<String, Object> cambio(String trato, String reglas) {
        Map<String, Object> m = new HashMap<>();
        m.put("trato", trato);
        m.put("reglas", reglas);
        return m;
    }

    @AfterEach
    void comoEstaba() {
        dueno().body(cambio("TU", null)).when().put(RUTA).then().statusCode(200);
    }

    @Test
    void guardaElTratoYLasReglas() {
        dueno().when().get(RUTA).then().statusCode(200).body("trato", equalTo("TU")).body("reglas", nullValue());
        dueno().body(cambio("USTED", "  Solo efectivo.  ")).when().put(RUTA).then().statusCode(200)
                .body("trato", equalTo("USTED")).body("reglas", equalTo("Solo efectivo."));
        dueno().when().get(RUTA).then().body("reglas", equalTo("Solo efectivo."));
        dueno().body(cambio("VOS", null)).when().put(RUTA).then().statusCode(400);
        dueno().body(cambio("TU", "a".repeat(1501))).when().put(RUTA).then().statusCode(400);
        given().when().get(RUTA).then().statusCode(401);
    }

    @Test
    void diceQueFalta() {
        String punto = "puntos.find { it.clave == '%s' }.listo";
        dueno().when().get(RUTA).then().statusCode(200)
                .body(punto.formatted("SERVICIOS"), equalTo(true))
                // En las pruebas el servidor no tiene token de Meta ni llave de Anthropic.
                .body(punto.formatted("SERVIDOR_META"), equalTo(false))
                .body(punto.formatted("SERVIDOR_IA"), equalTo(false))
                .body(punto.formatted("AVISOS"), equalTo(false));
        // Un negocio sin agenda en línea: no truena, queda pendiente.
        dueno().when().get("/api/admin/negocios/turamohoy/recepcionista").then().statusCode(200)
                .body(punto.formatted("SERVICIOS"), equalTo(false)).body(punto.formatted("HORARIOS"), equalTo(false));
        dueno().when().post("/api/admin/negocios/turamohoy/recepcionista/prueba-numero").then().statusCode(409)
                .body("mensaje", containsString("Phone number ID"));
    }

    @Test
    void alBorrarLaCuentaSeBorranSusChatsYNoLosDeOtros() {
        String tel = Clientes.telefonoNuevo();
        String otro = Clientes.telefonoNuevo();
        String token = Clientes.registrar("Lucía Chat", tel, "clave-cliente-1");
        QuarkusTransaction.requiringNew().run(() -> {
            Negocio n = Negocio.find("slug", SLUG).firstResult();
            for (String t : new String[]{tel, otro}) {
                WaConversacion c = WaConversacion.obtener(n, "521" + t, Instant.now());
                WaMensaje.nuevo(c, WaMensaje.ENTRANTE, "wamid.baja-" + t, "text", "Hola", Instant.now());
                Bitacora.delSistema(n, Bitacora.NEGOCIO, n.id, PaseAPersona.ACCION, "Lucía (" + t + "): quiere hablar.");
            }
        });
        given().auth().oauth2(token).contentType(ContentType.JSON).body(Map.of("contrasena", "clave-cliente-1"))
                .when().post("/api/clientes/yo/baja").then().statusCode(204);
        QuarkusTransaction.requiringNew().run(() -> {
            assertEquals(0, WaConversacion.count("telefono", tel));
            assertEquals(0, WaMensaje.count("wamid", "wamid.baja-" + tel));
            assertEquals(0, Bitacora.count("detalle like ?1", "%" + tel + "%"));
            assertEquals(1, WaConversacion.count("telefono", otro));
            assertEquals(1, WaMensaje.count("wamid", "wamid.baja-" + otro));
            assertEquals(1, Bitacora.count("detalle like ?1", "%" + otro + "%"));
        });
    }
}
