package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tablero del presidente: viajes, cobros, cancelaciones, choferes y calificaciones del periodo. */
@QuarkusTest
class TableroSitioTest {

    private static final String SITIO = "/api/admin/negocios/sitio-azteca/taxis";
    private static final String PEDIR = "/api/clientes/taxis/sitios/sitio-azteca/viajes";
    private static final String VIAJES = "/api/clientes/taxis/viajes/";

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    private static String entrar(String telefono, String contrasena) {
        return given().contentType(ContentType.JSON).body(Map.of("correo", telefono, "contrasena", contrasena))
                .when().post("/api/auth/entrar").then().statusCode(200).extract().path("token");
    }

    private record Chofer(int id, String token) {
    }

    private static String base(String dueno) {
        String tel = Clientes.telefonoNuevo();
        como(dueno).body(Map.of("nombre", "Base tablero", "telefono", tel, "contrasena", "clave-segura-9",
                "negocioSlug", "sitio-azteca", "rol", "BASE")).when().post("/api/admin/usuarios").then().statusCode(201);
        return entrar(tel, "clave-segura-9");
    }

    private static Chofer choferEnServicio(String base, String nombre) {
        String tel = Clientes.telefonoNuevo();
        Map<?, ?> alta = como(base).body(Map.of("nombre", nombre, "telefono", tel)).when()
                .post(SITIO + "/choferes").then().statusCode(201).extract().as(Map.class);
        int id = ((Number) ((Map<?, ?>) alta.get("chofer")).get("id")).intValue();
        como(base).body(Map.of("numero", "T" + tel.substring(tel.length() - 6), "titularId", id, "activa", true))
                .when().post(SITIO + "/unidades").then().statusCode(201);
        como(base).body(Map.of("tipo", "LLEGADA")).when().post(SITIO + "/lista/" + id).then().statusCode(200);
        return new Chofer(id, entrar(tel, (String) alta.get("contrasena")));
    }

    private static String probador(String dueno, String nombre) {
        String tel = Clientes.telefonoNuevo();
        String token = Clientes.registrar(nombre, tel, "clave-cliente-1");
        Object id = como(dueno).when().get("/api/admin/clientes?q=" + tel).then().extract().path("clientes[0].id");
        como(dueno).body(Map.of("probador", true)).when().put("/api/admin/clientes/" + id + "/probador").then().statusCode(200);
        return token;
    }

    private static int pedir(String pasajero, String origen) {
        Map<String, Object> s = new HashMap<>();
        s.put("origen", origen);
        s.put("destino", "Barrio de San José");
        s.put("pasajeros", 1);
        return como(pasajero).body(s).when().post(PEDIR).then().statusCode(201).extract().path("id");
    }

    private static void viajeCompleto(Chofer c, String pasajero, int cobrado) {
        int id = pedir(pasajero, "Centro");
        como(c.token()).when().post("/api/chofer/viajes/" + id + "/tomar").then().statusCode(200);
        como(c.token()).body(Map.of("estado", "LLEGO")).when().post("/api/chofer/viajes/" + id + "/estado").then().statusCode(200);
        como(c.token()).body(Map.of("estado", "A_BORDO")).when().post("/api/chofer/viajes/" + id + "/estado").then().statusCode(200);
        como(c.token()).body(Map.of("estado", "TERMINADO", "cobrado", cobrado)).when()
                .post("/api/chofer/viajes/" + id + "/estado").then().statusCode(200);
        if (cobrado == 70) {
            como(pasajero).body(Map.of("estrellas", 4)).when().post(VIAJES + id + "/calificacion").then().statusCode(200);
        }
    }

    private static Map<?, ?> tablero(String token, String query) {
        return como(token).when().get(SITIO + "/tablero" + query).then().statusCode(200).extract().as(Map.class);
    }

    private static long num(Map<?, ?> t, String campo) {
        return ((Number) ((Map<?, ?>) t.get("totales")).get(campo)).longValue();
    }

    private static double cobrado(Map<?, ?> t) {
        return ((Number) ((Map<?, ?>) t.get("totales")).get("cobrado")).doubleValue();
    }

    @Test
    void elPresidenteVeComoVaSuSitio() {
        String dueno = Sesiones.dueno();
        String presidente = PresidenteAzteca.token(dueno);
        String base = base(dueno);
        Map<?, ?> antes = tablero(presidente, "?dias=7&pruebas=true");

        Chofer chofer = choferEnServicio(base, "Chofer Tablero");
        String pasajero = probador(dueno, "Pasajero Tablero");
        viajeCompleto(chofer, pasajero, 50);
        viajeCompleto(chofer, pasajero, 70);
        int cancelado = pedir(pasajero, "Colonia Tablero");
        como(pasajero).body(Map.of("motivo", "Ya no lo necesito")).when().post(VIAJES + cancelado + "/cancelar").then().statusCode(200);

        Map<?, ?> t = tablero(presidente, "?dias=7&pruebas=true");
        assertEquals(7, ((List<?>) t.get("porDia")).size());
        assertEquals(24, ((List<?>) t.get("porHora")).size());
        assertEquals(num(antes, "pedidos") + 3, num(t, "pedidos"));
        assertEquals(num(antes, "terminados") + 2, num(t, "terminados"));
        assertEquals(num(antes, "cancelados") + 1, num(t, "cancelados"));
        assertEquals(num(antes, "canceladosPasajero") + 1, num(t, "canceladosPasajero"));
        assertEquals(cobrado(antes) + 120, cobrado(t), 0.001);
        assertNotNull(((Map<?, ?>) t.get("totales")).get("esperaMin"));
        assertEquals(num(antes, "alertasSos"), num(t, "alertasSos"));

        Map<?, ?> fila = ((List<?>) t.get("choferes")).stream().map(x -> (Map<?, ?>) x)
                .filter(x -> ((Number) x.get("id")).intValue() == chofer.id()).findFirst().orElseThrow();
        assertEquals(2, ((Number) fila.get("viajes")).intValue());
        assertEquals(120.0, ((Number) fila.get("cobrado")).doubleValue(), 0.001);
        assertEquals(4.0, ((Number) fila.get("estrellas")).doubleValue(), 0.001);
        assertEquals(1, ((Number) fila.get("calificaciones")).intValue());
        assertTrue(((List<?>) t.get("origenes")).stream().map(x -> ((Map<?, ?>) x).get("clave")).toList().contains("Centro"));

        // Sin los de prueba (todos los de esta prueba lo son), el chofer no aparece y se dice cuántos se dejaron fuera.
        Map<?, ?> sinPruebas = tablero(presidente, "?dias=7");
        assertEquals(false, sinPruebas.get("conPruebas"));
        assertTrue(((Number) sinPruebas.get("deprueba")).longValue() >= 3);
        assertTrue(((List<?>) sinPruebas.get("choferes")).stream()
                .noneMatch(x -> ((Number) ((Map<?, ?>) x).get("id")).intValue() == chofer.id()));

        // Hoy: un solo día. El administrador también lo ve; la base no; solo 1, 7 o 30 días.
        como(dueno).when().get(SITIO + "/tablero").then().statusCode(200).body("dias", equalTo(1)).body("porDia", hasSize(1));
        como(base).when().get(SITIO + "/tablero").then().statusCode(403);
        como(presidente).when().get(SITIO + "/tablero?dias=5").then().statusCode(400);
    }
}
