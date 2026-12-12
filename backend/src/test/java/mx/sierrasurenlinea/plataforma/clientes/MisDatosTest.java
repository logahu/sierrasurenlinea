package mx.sierrasurenlinea.plataforma.clientes;

import mx.sierrasurenlinea.plataforma.clientes.resource.ClienteResource;
import mx.sierrasurenlinea.plataforma.clientes.resource.MisDatosResource;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Reglas 2, 3 y 6 del checklist legal: términos, mis datos y permiso para promociones. */
@QuarkusTest
class MisDatosTest {

    @Test
    void sinAceptarTerminosNoHayCuentaYSeGuardaQuienYCuando() {
        String tel = Clientes.telefonoNuevo();
        given().contentType(ContentType.JSON)
                .body(Map.of("nombre", "Sin Términos", "telefono", tel, "contrasena", "clave-cliente-1",
                        "aceptaPrivacidad", true, "aceptaTerminos", false))
                .when().post("/api/clientes/registro").then().statusCode(400);

        given().contentType(ContentType.JSON)
                .body(Map.of("nombre", "Con Términos", "telefono", tel, "contrasena", "clave-cliente-1",
                        "aceptaPrivacidad", true, "aceptaTerminos", true))
                .when().post("/api/clientes/registro").then().statusCode(201)
                // Las promociones nunca vienen marcadas.
                .body("cliente.aceptaPromociones", equalTo(false));
        QuarkusTransaction.requiringNew().run(() -> {
            Cliente c = Cliente.porTelefono(tel).orElseThrow();
            assertNotNull(c.terminosAceptados);
            assertEquals(ClienteResource.VERSION_TERMINOS, c.terminosVersion);
            assertEquals(ClienteResource.VERSION_PRIVACIDAD, c.privacidadVersion);
            assertFalse(c.aceptaPromociones);
        });
    }

    @Test
    void promocionesSoloConPermisoYSeQuitanCuandoQuiera() {
        String tel = Clientes.telefonoNuevo();
        String token = given().contentType(ContentType.JSON)
                .body(Map.of("nombre", "Promo", "telefono", tel, "contrasena", "clave-cliente-1",
                        "aceptaPrivacidad", true, "aceptaTerminos", true, "aceptaPromociones", true))
                .when().post("/api/clientes/registro").then().statusCode(201)
                .body("cliente.aceptaPromociones", equalTo(true)).extract().path("token");

        given().auth().oauth2(token).contentType(ContentType.JSON).body(Map.of("acepta", false))
                .when().put("/api/clientes/yo/promociones").then().statusCode(200)
                .body("aceptaPromociones", equalTo(false));
        given().auth().oauth2(token).when().get("/api/clientes/yo").then().body("aceptaPromociones", equalTo(false));
        QuarkusTransaction.requiringNew().run(() -> assertEquals(1L,
                Bitacora.count("actorTipo = 'CLIENTE' and accion = 'Dejó de recibir promociones' and entidadId = ?1",
                        Cliente.porTelefono(tel).orElseThrow().id)));
    }

    @Test
    void descargoMisDatos() {
        String tel = Clientes.telefonoNuevo();
        String token = Clientes.registrar("Descarga", tel, "clave-cliente-1");
        given().auth().oauth2(token).when().get("/api/clientes/yo/datos").then().statusCode(200)
                .header("Content-Disposition", containsString("attachment"))
                .body("cuenta.telefono", equalTo(tel))
                .body("consentimientos.terminosVersion", equalTo(ClienteResource.VERSION_TERMINOS))
                .body("consentimientos.privacidadAceptada", notNullValue())
                .body("pedidos.size()", equalTo(0))
                .body("dispositivosConAvisos", equalTo(0))
                .body("lealtad.size()", equalTo(0));
        // Los apartados que aportan los módulos van en el mismo orden que antes del refactor.
        String json = given().auth().oauth2(token).when().get("/api/clientes/yo/datos").then().extract().asString();
        int[] posiciones = java.util.stream.Stream.of("\"generado\"", "\"cuenta\"", "\"origen\"",
                        "\"consentimientos\"", "\"dispositivosConAvisos\"", "\"pedidos\"", "\"lealtad\"")
                .mapToInt(json::indexOf).toArray();
        for (int i = 0; i < posiciones.length; i++) {
            assertTrue(posiciones[i] >= 0 && (i == 0 || posiciones[i] > posiciones[i - 1]), "orden de apartados: " + json);
        }
        given().when().get("/api/clientes/yo/datos").then().statusCode(401);
    }

    @Test
    void borroMiCuentaYMisDatosSeAnonimizan() {
        String tel = Clientes.telefonoNuevo();
        String token = Clientes.registrar("Borrar Cuenta", tel, "clave-cliente-1");
        long id = ((Number) given().auth().oauth2(token).when().get("/api/clientes/yo").then().extract().path("id")).longValue();

        given().auth().oauth2(token).contentType(ContentType.JSON).body(Map.of("contrasena", "otra-clave-mala"))
                .when().post("/api/clientes/yo/baja").then().statusCode(400);
        given().auth().oauth2(token).contentType(ContentType.JSON).body(Map.of("contrasena", "clave-cliente-1"))
                .when().post("/api/clientes/yo/baja").then().statusCode(204);

        // La sesión deja de servir y ya no puede entrar.
        given().auth().oauth2(token).when().get("/api/clientes/yo").then().statusCode(401);
        given().contentType(ContentType.JSON).body(Map.of("telefono", tel, "contrasena", "clave-cliente-1"))
                .when().post("/api/clientes/entrar").then().statusCode(401);
        assertTrue(QuarkusTransaction.requiringNew().call(() -> Cliente.porTelefono(tel).isEmpty()));

        // Con el mismo teléfono puede abrir una cuenta nueva.
        Clientes.registrar("Regresé", tel, "clave-cliente-2");

        QuarkusTransaction.requiringNew().run(() -> {
            Cliente borrado = Cliente.findById(id);
            assertNotNull(borrado.eliminado);
            assertTrue(borrado.telefono.startsWith("X"));
            assertEquals(DatosDeCliente.ELIMINADO, borrado.nombre);
            assertNull(borrado.correo);
            assertNull(borrado.contrasenaHash);
            assertFalse(borrado.activo);
            assertEquals(0L, Bitacora.count("actorTipo = 'CLIENTE' and actorId = ?1 and actorNombre <> ?2",
                    borrado.id, DatosDeCliente.ELIMINADO));
        });
    }
}
