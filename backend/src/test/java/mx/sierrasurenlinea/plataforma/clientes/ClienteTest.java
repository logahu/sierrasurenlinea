package mx.sierrasurenlinea.plataforma.clientes;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;

@QuarkusTest
class ClienteTest {

    @Test
    void registroEntrarYPerfil() {
        String tel = Clientes.telefonoNuevo();
        // Sin aceptar el aviso de privacidad no hay cuenta.
        given().contentType(ContentType.JSON)
                .body(Map.of("nombre", "Rosa", "telefono", tel, "contrasena", "clave-cliente-1", "aceptaPrivacidad", false))
                .when().post("/api/clientes/registro").then().statusCode(400);

        String token = Clientes.registrar("Rosa", tel, "clave-cliente-1");
        // Mismo teléfono, otra cuenta: no.
        given().contentType(ContentType.JSON)
                .body(Map.of("nombre", "Otra", "telefono", tel, "contrasena", "clave-cliente-1", "aceptaPrivacidad", true, "aceptaTerminos", true))
                .when().post("/api/clientes/registro").then().statusCode(409);

        given().contentType(ContentType.JSON).body(Map.of("telefono", tel, "contrasena", "mala-clave-99"))
                .when().post("/api/clientes/entrar").then().statusCode(401);
        given().contentType(ContentType.JSON).body(Map.of("telefono", tel, "contrasena", "clave-cliente-1"))
                .when().post("/api/clientes/entrar").then().statusCode(200)
                .body("token", notNullValue()).body("cliente.nombre", equalTo("Rosa"));

        Map<String, Object> edicion = new HashMap<>();
        edicion.put("nombre", "Rosa María");
        edicion.put("direccion", "Calle 5 de Mayo 3");
        edicion.put("lat", 16.3283);
        edicion.put("lng", -96.5961);
        given().auth().oauth2(token).contentType(ContentType.JSON).body(edicion)
                .when().put("/api/clientes/yo").then().statusCode(200).body("direccion", equalTo("Calle 5 de Mayo 3"));
        given().auth().oauth2(token).when().get("/api/clientes/yo").then().statusCode(200)
                .body("nombre", equalTo("Rosa María")).body("telefono", equalTo(tel))
                .body("lat", equalTo(16.3283f)).body("lng", equalTo(-96.5961f));

        // El token del cliente no abre el panel.
        given().auth().oauth2(token).when().get("/api/admin/pedidos").then().statusCode(403);
        given().when().get("/api/clientes/yo").then().statusCode(401);
    }

    @Test
    void elAdministradorVeYDaDeBajaClientes() {
        String tel = Clientes.telefonoNuevo();
        String token = Clientes.registrar("Baja Lógica", tel, "clave-cliente-1");
        String dueno = Sesiones.dueno();
        int id = given().auth().oauth2(dueno).when().get("/api/admin/clientes?q=" + tel)
                .then().statusCode(200).body("clientes.telefono", hasItem(tel)).extract().path("clientes[0].id");
        given().auth().oauth2(dueno).contentType(ContentType.JSON).body(Map.of("activo", false))
                .when().put("/api/admin/clientes/" + id + "/activo").then().statusCode(200).body("activo", equalTo(false));
        // Ya no entra, y su sesión deja de servir; el registro se conserva.
        given().auth().oauth2(token).when().get("/api/clientes/yo").then().statusCode(401);
        given().contentType(ContentType.JSON).body(Map.of("telefono", tel, "contrasena", "clave-cliente-1"))
                .when().post("/api/clientes/entrar").then().statusCode(401);
        given().auth().oauth2(dueno).when().get("/api/admin/clientes?q=" + tel).then().body("clientes[0].activo", equalTo(false));
        // Contraseña nueva puesta por el administrador (y se devuelve el acceso).
        given().auth().oauth2(dueno).contentType(ContentType.JSON).body(Map.of("activo", true))
                .when().put("/api/admin/clientes/" + id + "/activo").then().statusCode(200);
        given().auth().oauth2(dueno).contentType(ContentType.JSON).body(Map.of("nueva", "corta"))
                .when().put("/api/admin/clientes/" + id + "/contrasena").then().statusCode(400);
        given().auth().oauth2(dueno).contentType(ContentType.JSON).body(Map.of("nueva", "nueva-clave-22"))
                .when().put("/api/admin/clientes/" + id + "/contrasena").then().statusCode(204);
        given().contentType(ContentType.JSON).body(Map.of("telefono", tel, "contrasena", "nueva-clave-22"))
                .when().post("/api/clientes/entrar").then().statusCode(200);
        // Un cliente no ve la lista.
        given().auth().oauth2(Clientes.nuevo("Curioso")).when().get("/api/admin/clientes").then().statusCode(403);
    }

    @Test
    void elClienteActivaYQuitaLosAvisosDeSusPedidos() {
        String token = Clientes.nuevo("Avisos");
        given().auth().oauth2(token).when().get("/api/clientes/push/clave").then().statusCode(200)
                .body("clave", notNullValue());
        Map<String, Object> s = Map.of("endpoint", "https://push.ejemplo.mx/cliente-" + System.nanoTime(),
                "p256dh", "BNcRdreALRFXTkOOUHK1EtK2wtaz5Ry4YfYCA_0QTpQtUbVlUls0VJXg7A8u-Ts1XbjhazAkj7I99e8QcYP7DkM",
                "auth", "tBHItJI5svbpez7KI4CCXg");
        given().auth().oauth2(token).contentType(ContentType.JSON).body(s).when().post("/api/clientes/push")
                .then().statusCode(204);
        given().auth().oauth2(token).contentType(ContentType.JSON).body(s).when().delete("/api/clientes/push")
                .then().statusCode(204);
        given().contentType(ContentType.JSON).body(s).when().post("/api/clientes/push").then().statusCode(401);
    }

    @Test
    void elAdministradorFiltraYPaginaClientes() {
        String dueno = Sesiones.dueno();
        String sufijo = Clientes.telefonoNuevo().substring(4);
        String tel = Clientes.telefonoNuevo();
        Clientes.registrar("Zacarías Filtro " + sufijo, tel, "clave-cliente-1");

        // Por nombre, por parte del teléfono y sin coincidencias.
        given().auth().oauth2(dueno).when().get("/api/admin/clientes?q=zacarías filtro " + sufijo)
                .then().statusCode(200).body("total", equalTo(1)).body("clientes[0].telefono", equalTo(tel))
                .body("porPagina", equalTo(25)).body("conteos.todos", equalTo(1));
        given().auth().oauth2(dueno).when().get("/api/admin/clientes?q=" + tel.substring(3))
                .then().body("clientes.telefono", hasItem(tel));

        // Grupos y pedidos.
        given().auth().oauth2(dueno).when().get("/api/admin/clientes?q=" + tel + "&grupo=probadores")
                .then().body("total", equalTo(0));
        given().auth().oauth2(dueno).when().get("/api/admin/clientes?q=" + tel + "&pedidos=sin&orden=visita")
                .then().body("total", equalTo(1));
        given().auth().oauth2(dueno).when().get("/api/admin/clientes?q=" + tel + "&pedidos=con&orden=pedidos")
                .then().body("total", equalTo(0));
        given().auth().oauth2(dueno).when().get("/api/admin/clientes?orden=nombre&pagina=0")
                .then().statusCode(200).body("pagina", equalTo(0));
    }
}
