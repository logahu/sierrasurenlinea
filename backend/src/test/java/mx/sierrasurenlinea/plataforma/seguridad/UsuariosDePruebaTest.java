package mx.sierrasurenlinea.plataforma.seguridad;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class UsuariosDePruebaTest {

    private static List<Map<String, Object>> crear(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON)
                .when().post("/api/admin/pruebas/usuarios")
                .then().statusCode(200)
                .extract().jsonPath().getList("$");
    }

    private static Map<String, Object> fila(List<Map<String, Object>> filas, String nombre) {
        return filas.stream().filter(f -> nombre.equals(f.get("nombre"))).findFirst().orElseThrow();
    }

    @Test
    void creaClientesEncargadosYRepartidoresQueSePuedenDarDeBaja() {
        String token = Sesiones.dueno();
        int negocios = given().auth().oauth2(token).when().get("/api/admin/negocios")
                .then().statusCode(200).extract().jsonPath().getList("$").size();
        // Un encargado real: su negocio no debe recibir encargado de prueba.
        String slug = given().auth().oauth2(token).when().get("/api/admin/negocios")
                .then().extract().jsonPath().getString("[0].slug");
        Integer real = given().auth().oauth2(token).contentType(ContentType.JSON)
                .body(Map.of("nombre", "Encargado Real", "telefono", mx.sierrasurenlinea.plataforma.clientes.Clientes.telefonoNuevo(),
                        "contrasena", "clave-segura-9", "negocioSlug", slug, "rol", "ENCARGADO"))
                .when().post("/api/admin/usuarios")
                .then().extract().path("id");
        try {
            List<Map<String, Object>> filas = crear(token);
            assertEquals(10 + negocios + 8, filas.size());
            assertEquals(10, filas.stream().filter(f -> "Cliente".equals(f.get("tipo"))).count());
            assertEquals(8, filas.stream().filter(f -> "Repartidor".equals(f.get("tipo"))).count());

            // El cliente entra con la contraseña generada y es probador.
            Map<String, Object> cliente = fila(filas, "🧪 PRUEBA Cliente 01");
            assertEquals("5550000001", cliente.get("telefono"));
            String claveCliente = (String) cliente.get("contrasena");
            assertNotNull(claveCliente);
            String tokenCliente = given().contentType(ContentType.JSON)
                    .body(Map.of("telefono", "5550000001", "contrasena", claveCliente))
                    .when().post("/api/clientes/entrar")
                    .then().statusCode(200).extract().path("token");
            given().auth().oauth2(tokenCliente).when().get("/api/clientes/yo")
                    .then().statusCode(200);

            // El repartidor entra al panel con su teléfono.
            Map<String, Object> repartidor = fila(filas, "🧪 PRUEBA Repartidor 01");
            Sesiones.entrar((String) repartidor.get("telefono"), (String) repartidor.get("contrasena"));

            // El negocio con encargado real no se toca.
            assertTrue(filas.stream().anyMatch(f -> "Encargado".equals(f.get("tipo"))
                    && "Omitido: ya tiene encargado".equals(f.get("estado")) && f.get("contrasena") == null));
            assertTrue(filas.stream().anyMatch(f -> "Encargado".equals(f.get("tipo"))
                    && String.valueOf(f.get("nombre")).startsWith("🧪 PRUEBA Encargado ")));

            // La lista del equipo los marca como de prueba.
            given().auth().oauth2(token).when().get("/api/admin/usuarios")
                    .then().body("find { it.telefono == '5550000101' }.dePrueba", org.hamcrest.Matchers.equalTo(true))
                    .body("find { it.telefono == '5550000101' }.entregas", org.hamcrest.Matchers.equalTo(0));
            given().auth().oauth2(token).when().get("/api/admin/clientes?grupo=prueba&q=5550000001")
                    .then().body("clientes[0].dePrueba", org.hamcrest.Matchers.equalTo(true));

            // Pulsar otra vez no duplica: renueva la contraseña.
            List<Map<String, Object>> otraVez = crear(token);
            assertEquals(filas.size(), otraVez.size());
            Map<String, Object> mismo = fila(otraVez, "🧪 PRUEBA Cliente 01");
            assertEquals("Contraseña nueva", mismo.get("estado"));
            assertNotEquals(claveCliente, mismo.get("contrasena"));
        } finally {
            Map<String, Object> baja = given().auth().oauth2(token).contentType(ContentType.JSON)
                    .when().post("/api/admin/pruebas/baja")
                    .then().statusCode(200).extract().as(Map.class);
            // Al menos los 10 clientes; puede haber pasajeros de prueba de los equipos por negocio.
            assertTrue(((Number) baja.get("clientes")).intValue() >= 10);
            assertTrue(((Number) baja.get("usuarios")).intValue() >= 8);
            if (real != null) {
                given().auth().oauth2(token).contentType(ContentType.JSON)
                        .body(Map.of("nombre", "Encargado Real", "activo", false))
                        .when().put("/api/admin/usuarios/" + real).then().statusCode(200);
            }
        }

        // Ya sin acceso.
        given().contentType(ContentType.JSON)
                .body(Map.of("correo", "5550000101", "contrasena", "lo-que-sea-123"))
                .when().post("/api/auth/entrar")
                .then().statusCode(401);
    }

    @Test
    void soloElAdministrador() {
        given().contentType(ContentType.JSON).when().post("/api/admin/pruebas/usuarios").then().statusCode(401);
    }

    @Test
    void equipoDePruebaDeUnSitioDeTaxis() {
        String token = Sesiones.dueno();
        List<Map<String, Object>> filas = given().auth().oauth2(token).contentType(ContentType.JSON)
                .when().post("/api/admin/pruebas/negocios/sitio-azteca/usuarios")
                .then().statusCode(200).extract().jsonPath().getList("$");
        // Presidente (uno por sitio), 2 choferes, 2 de la base y 2 pasajeros.
        assertEquals(7, filas.size());
        assertEquals(1, filas.stream().filter(f -> "Presidente".equals(f.get("tipo"))).count());
        for (String tipo : List.of("Chofer", "Base", "Pasajero")) {
            assertEquals(2, filas.stream().filter(f -> tipo.equals(f.get("tipo"))).count(), tipo);
        }
        Map<String, Object> chofer = fila(filas, "🧪 PRUEBA Chofer 1 · Sitio Azteca");
        assertEquals("5553000921", chofer.get("telefono"));
        assertEquals("Sitio Azteca", chofer.get("negocio"));

        // El chofer entra al panel con su contraseña; el pasajero entra a su cuenta.
        given().contentType(ContentType.JSON)
                .body(Map.of("correo", "5553000921", "contrasena", chofer.get("contrasena")))
                .when().post("/api/auth/entrar").then().statusCode(200);
        Map<String, Object> pasajero = fila(filas, "🧪 PRUEBA Pasajero 1 · Sitio Azteca");
        given().contentType(ContentType.JSON)
                .body(Map.of("telefono", "5553000941", "contrasena", pasajero.get("contrasena")))
                .when().post("/api/clientes/entrar").then().statusCode(200);

        // Volver a pulsar renueva las mismas cuentas, sin duplicarlas.
        List<Map<String, Object>> otra = given().auth().oauth2(token).contentType(ContentType.JSON)
                .when().post("/api/admin/pruebas/negocios/sitio-azteca/usuarios")
                .then().statusCode(200).extract().jsonPath().getList("$");
        assertEquals("Contraseña nueva", fila(otra, "🧪 PRUEBA Chofer 1 · Sitio Azteca").get("estado"));

        given().auth().oauth2(token).contentType(ContentType.JSON)
                .when().post("/api/admin/pruebas/negocios/no-existe/usuarios").then().statusCode(404);
    }
}
