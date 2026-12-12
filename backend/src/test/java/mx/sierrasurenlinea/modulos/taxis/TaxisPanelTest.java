package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

@QuarkusTest
class TaxisPanelTest {

    private static final String BASE = "/api/admin/negocios/sitio-azteca/taxis";

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    private static String entrar(String telefono, String contrasena) {
        return given().contentType(ContentType.JSON).body(Map.of("correo", telefono, "contrasena", contrasena))
                .when().post("/api/auth/entrar").then().statusCode(200).extract().path("token");
    }

    /** Crea una cuenta con rol de taxis desde Usuarios y devuelve su token. */
    private static String cuenta(String dueno, String rol, String telefono) {
        como(dueno).body(Map.of("nombre", "Prueba " + rol, "telefono", telefono, "contrasena", "clave-segura-9",
                        "negocioSlug", "sitio-azteca", "rol", rol))
                .when().post("/api/admin/usuarios").then().statusCode(201);
        return entrar(telefono, "clave-segura-9");
    }

    private static Map<String, Object> chofer(String nombre, String telefono) {
        Map<String, Object> m = new HashMap<>();
        m.put("nombre", nombre);
        m.put("telefono", telefono);
        m.put("licencia", "oax-123");
        m.put("licenciaVence", "2020-01-31");
        return m;
    }

    @Test
    void baseDaDeAltaUnidadesChoferesYAsignaElChoferDelDia() {
        String dueno = Sesiones.dueno();
        // Base y chofer solo existen en sitios de taxis.
        como(dueno).body(Map.of("nombre", "X", "telefono", Clientes.telefonoNuevo(), "contrasena", "clave-segura-9",
                        "negocioSlug", "encarguitos", "rol", "BASE"))
                .when().post("/api/admin/usuarios").then().statusCode(400);

        String base = cuenta(dueno, "BASE", Clientes.telefonoNuevo());
        como(base).when().get(BASE).then().statusCode(200)
                .body("nombre", equalTo("Sitio Azteca")).body("turnoInicio", equalTo("06:00"))
                .body("turnoFin", equalTo("22:00")).body("esPresidente", equalTo(false));
        // La base no cambia el turno ni ve otros negocios.
        como(base).body(Map.of("inicio", "07:00", "fin", "21:00")).when().put(BASE + "/turno").then().statusCode(403);
        como(base).when().get("/api/admin/negocios/encarguitos/taxis").then().statusCode(404);

        // Alta de dos choferes: la contraseña viene en la respuesta y sirve para entrar.
        String tel1 = Clientes.telefonoNuevo();
        Map<String, Object> nuevo = como(base).body(chofer("Juan Pérez", tel1)).when().post(BASE + "/choferes")
                .then().statusCode(201).body("chofer.licencia", equalTo("OAX-123"))
                .body("chofer.licenciaVencida", equalTo(true)).extract().as(Map.class);
        int juan = ((Number) ((Map<?, ?>) nuevo.get("chofer")).get("id")).intValue();
        String tokenJuan = entrar(tel1, (String) nuevo.get("contrasena"));
        int pedro = como(base).body(chofer("Pedro Ruiz", Clientes.telefonoNuevo())).when().post(BASE + "/choferes")
                .then().statusCode(201).extract().path("chofer.id");
        // Teléfono repetido: no.
        como(base).body(chofer("Otro", tel1)).when().post(BASE + "/choferes").then().statusCode(409);

        // Unidad 7 con Juan de titular; número repetido: no.
        Map<String, Object> unidad = new HashMap<>(Map.of("numero", "7", "placas", "abc-123-a", "modelo", "Tsuru 2015",
                "color", "Naranja", "titularId", juan, "activa", true));
        int u7 = como(base).body(unidad).when().post(BASE + "/unidades").then().statusCode(201)
                .body("placas", equalTo("ABC-123-A")).body("titular.nombre", equalTo("Juan Pérez")).extract().path("id");
        como(base).body(unidad).when().post(BASE + "/unidades").then().statusCode(409);
        Map<String, Object> otra = new HashMap<>(unidad);
        otra.put("numero", "8");
        otra.put("titularId", null);
        int u8 = como(base).body(otra).when().post(BASE + "/unidades").then().statusCode(201).extract().path("id");

        // Un chofer solo es titular de una unidad: Juan ya lo es de la 7.
        Map<String, Object> conJuan = new HashMap<>(otra);
        conJuan.put("numero", "9");
        conJuan.put("titularId", juan);
        como(base).body(conJuan).when().post(BASE + "/unidades").then().statusCode(409);
        conJuan.put("numero", "8");
        como(base).body(conJuan).when().put(BASE + "/unidades/" + u8).then().statusCode(409);
        // Guardar de nuevo la 7 con el mismo titular sí se puede.
        como(base).body(unidad).when().put(BASE + "/unidades/" + u7).then().statusCode(200);

        // Sin confirmar, hoy se sugiere al titular.
        como(base).when().get(BASE + "/hoy").then().statusCode(200)
                .body("find { it.unidad.id == " + u7 + " }.confirmado", equalTo(false))
                .body("find { it.unidad.id == " + u7 + " }.chofer.nombre", equalTo("Juan Pérez"));

        // Rotación: hoy Pedro maneja la 7; Juan, la 8.
        como(base).body(Map.of("choferId", pedro)).when().put(BASE + "/hoy/" + u7).then().statusCode(200)
                .body("find { it.unidad.id == " + u7 + " }.chofer.nombre", equalTo("Pedro Ruiz"))
                .body("find { it.unidad.id == " + u7 + " }.confirmado", equalTo(true));
        // Pedro no puede estar en dos unidades el mismo día.
        como(base).body(Map.of("choferId", pedro)).when().put(BASE + "/hoy/" + u8).then().statusCode(409);
        como(base).body(Map.of("choferId", juan)).when().put(BASE + "/hoy/" + u8).then().statusCode(200);

        // El chofer ve su unidad de hoy.
        como(tokenJuan).when().get("/api/chofer/hoy").then().statusCode(200)
                .body("unidad.numero", equalTo("8")).body("esTitular", equalTo(false))
                .body("sitio", equalTo("Sitio Azteca")).body("licenciaVencida", equalTo(true));
        // El chofer no entra al panel del sitio.
        como(tokenJuan).when().get(BASE).then().statusCode(403);

        // Quitar a Juan de la 8: ya no tiene unidad hoy.
        HashMap<String, Object> sinChofer = new HashMap<>();
        sinChofer.put("choferId", null);
        como(base).body(sinChofer).when().put(BASE + "/hoy/" + u8).then().statusCode(200);
        como(tokenJuan).when().get("/api/chofer/hoy").then().statusCode(200).body("unidad", nullValue());

        // La base edita al chofer y todo queda en el historial con el antes y el después.
        Map<String, Object> edicion = chofer("Juan Pérez López", tel1);
        edicion.put("licenciaVence", "2030-01-31");
        como(base).body(edicion).when().put(BASE + "/choferes/" + juan).then().statusCode(200)
                .body("licenciaVencida", equalTo(false));
        como(dueno).when().get("/api/admin/historial?entidad=CHOFER").then().statusCode(200)
                .body("renglones.accion", hasItem("Editó al chofer Juan Pérez López"));
        como(dueno).when().get("/api/admin/historial?entidad=CHOFER_DIA").then().statusCode(200)
                .body("renglones.accion", hasItem("Hoy la Unidad 7 (ABC-123-A) la maneja Pedro Ruiz"));

        // Contraseña nueva para el chofer.
        como(base).when().post(BASE + "/choferes/" + juan + "/contrasena").then().statusCode(200)
                .body("contrasena", notNullValue());

        // El administrador cambia el turno.
        como(dueno).body(Map.of("inicio", "06:00", "fin", "22:00")).when().put(BASE + "/turno").then().statusCode(200);
        como(dueno).body(Map.of("inicio", "22:00", "fin", "06:00")).when().put(BASE + "/turno").then().statusCode(400);
    }
}
