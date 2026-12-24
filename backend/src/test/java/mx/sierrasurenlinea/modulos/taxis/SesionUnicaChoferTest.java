package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Sesión única del chofer: una de la app y una del navegador; de cada tipo, solo sirve la última. */
@QuarkusTest
class SesionUnicaChoferTest {

    private static final String SITIO = "/api/admin/negocios/sitio-azteca/taxis";

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    private static String entrar(String usuario, String contrasena) {
        return given().contentType(ContentType.JSON).body(Map.of("correo", usuario, "contrasena", contrasena))
                .when().post("/api/auth/entrar").then().statusCode(200).extract().path("token");
    }

    private static String entrarEnApp(String usuario, String contrasena, String agente) {
        return given().contentType(ContentType.JSON).header("User-Agent", agente)
                .body(Map.of("correo", usuario, "contrasena", contrasena))
                .when().post("/api/auth/entrar").then().statusCode(200).extract().path("token");
    }

    private record Alta(int id, String telefono, String contrasena) {
    }

    private static Alta altaDeChofer(String dueno, String nombre) {
        String tel = Clientes.telefonoNuevo();
        Map<?, ?> r = como(dueno).body(Map.of("nombre", nombre, "telefono", tel)).when()
                .post(SITIO + "/choferes").then().statusCode(201).extract().as(Map.class);
        int id = ((Number) ((Map<?, ?>) r.get("chofer")).get("id")).intValue();
        return new Alta(id, tel, (String) r.get("contrasena"));
    }

    @Test
    void alEntrarEnOtroCelularSeCierraLaSesionDelPrimero() {
        Alta c = altaDeChofer(Sesiones.dueno(), "Chofer dos celulares");
        String celularA = entrar(c.telefono(), c.contrasena());
        como(celularA).when().get("/api/chofer/hoy").then().statusCode(200);

        String celularB = entrar(c.telefono(), c.contrasena());

        como(celularB).when().get("/api/chofer/hoy").then().statusCode(200);
        como(celularA).when().get("/api/chofer/hoy").then().statusCode(401)
                .body("mensaje", containsString("otro celular"));
        como(celularA).body(Map.of("lat", 16.3285, "lng", -96.5962)).when()
                .post("/api/chofer/ubicacion").then().statusCode(401);
    }

    @Test
    void laContrasenaNuevaCierraLaSesionAbierta() {
        String dueno = Sesiones.dueno();
        Alta c = altaDeChofer(dueno, "Chofer olvidó contraseña");
        String viejo = entrar(c.telefono(), c.contrasena());

        String nueva = como(dueno).when().post(SITIO + "/choferes/" + c.id() + "/contrasena")
                .then().statusCode(200).extract().path("contrasena");

        como(viejo).when().get("/api/chofer/hoy").then().statusCode(401);
        como(entrar(c.telefono(), nueva)).when().get("/api/chofer/hoy").then().statusCode(200);
    }

    @Test
    void laAppYElNavegadorConviven() {
        String dueno = Sesiones.dueno();
        Alta c = altaDeChofer(dueno, "Chofer app y navegador");
        String app = entrarEnApp(c.telefono(), c.contrasena(), "SierraSurChofer/0.1.3");
        String web = entrar(c.telefono(), c.contrasena());
        como(app).when().get("/api/chofer/hoy").then().statusCode(200);
        como(web).when().get("/api/chofer/hoy").then().statusCode(200);

        // Otra app cierra solo la app anterior (también con la versión que ya está instalada).
        String app2 = entrarEnApp(c.telefono(), c.contrasena(), "okhttp/4.12.0");
        como(app).when().get("/api/chofer/hoy").then().statusCode(401).body("mensaje", containsString("otro celular"));
        como(app2).when().get("/api/chofer/hoy").then().statusCode(200);
        como(web).when().get("/api/chofer/hoy").then().statusCode(200);

        // La contraseña nueva cierra las dos.
        como(dueno).when().post(SITIO + "/choferes/" + c.id() + "/contrasena").then().statusCode(200);
        como(app2).when().get("/api/chofer/hoy").then().statusCode(401);
        como(web).when().get("/api/chofer/hoy").then().statusCode(401);
    }

    @Test
    void mientrasLaAppMandaLaUbicacionElNavegadorNoLaPisa() {
        String dueno = Sesiones.dueno();
        Alta c = altaDeChofer(dueno, "Chofer ubicación doble");
        como(dueno).body(Map.of("numero", "S" + c.telefono().substring(4), "titularId", c.id(), "activa", true))
                .when().post(SITIO + "/unidades").then().statusCode(201);
        como(dueno).body(Map.of("tipo", "LLEGADA")).when().post(SITIO + "/lista/" + c.id()).then().statusCode(200);
        String app = entrarEnApp(c.telefono(), c.contrasena(), "SierraSurChofer/0.1.3");
        String web = entrar(c.telefono(), c.contrasena());
        manda(web, 16.30);
        como(web).when().get("/api/chofer/hoy").then().body("ubicacionPorApp", equalTo(false));
        manda(app, 16.31);
        como(web).when().get("/api/chofer/hoy").then().body("ubicacionPorApp", equalTo(true));
        manda(web, 16.32);
        como(web).when().delete("/api/chofer/ubicacion").then().statusCode(204);
        assertEquals(16.31, latitud(c), 0.0001);

        // La app calla más de un minuto: el navegador la releva.
        QuarkusTransaction.requiringNew().run(() ->
                UbicacionChofer.<UbicacionChofer>findById((long) c.id()).actualizado = Instant.now().minusSeconds(90));
        manda(web, 16.33);
        assertEquals(16.33, latitud(c), 0.0001);
        manda(app, 16.34);
        como(app).when().delete("/api/chofer/ubicacion").then().statusCode(204);
        assertNull(QuarkusTransaction.requiringNew().call(() -> UbicacionChofer.findById((long) c.id())));
        como(dueno).body(Map.of("tipo", "SALIDA")).when().post(SITIO + "/lista/" + c.id()).then().statusCode(200);
    }

    private static void manda(String token, double lat) {
        como(token).body(Map.of("lat", lat, "lng", -96.5962)).when().post("/api/chofer/ubicacion").then().statusCode(204);
    }

    private static double latitud(Alta c) {
        return QuarkusTransaction.requiringNew().call(() ->
                UbicacionChofer.<UbicacionChofer>findById((long) c.id()).lat.doubleValue());
    }

    @Test
    void elPanelSiPermiteVariasSesiones() {
        String pc = Sesiones.dueno();
        String celular = Sesiones.dueno();
        como(pc).when().get("/api/auth/yo").then().statusCode(200);
        como(celular).when().get("/api/auth/yo").then().statusCode(200);
    }
}
