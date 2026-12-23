package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;

/** Sesión única del chofer: solo sirve el token del último celular donde entró. */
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
    void elPanelSiPermiteVariasSesiones() {
        String pc = Sesiones.dueno();
        String celular = Sesiones.dueno();
        como(pc).when().get("/api/auth/yo").then().statusCode(200);
        como(celular).when().get("/api/auth/yo").then().statusCode(200);
    }
}
