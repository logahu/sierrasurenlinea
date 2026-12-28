package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import mx.sierrasurenlinea.plataforma.comun.Ubicacion;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Recorrido del viaje: se anota con la ubicación del chofer y lo revisa la base. */
@QuarkusTest
class RutaDelViajeTest {

    private static final String SITIO = "/api/admin/negocios/sitio-azteca/taxis";
    private static final String PEDIR = "/api/clientes/taxis/sitios/sitio-azteca/viajes";

    @Inject
    RutaDelViaje rutas;

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    private static String entrar(String telefono, String contrasena) {
        return given().contentType(ContentType.JSON).body(Map.of("correo", telefono, "contrasena", contrasena))
                .when().post("/api/auth/entrar").then().statusCode(200).extract().path("token");
    }

    private record Chofer(int id, String token) {
    }

    private static String usuario(String dueno, String nombre, String rol) {
        String tel = Clientes.telefonoNuevo();
        como(dueno).body(Map.of("nombre", nombre, "telefono", tel, "contrasena", "clave-segura-9",
                "negocioSlug", "sitio-azteca", "rol", rol)).when().post("/api/admin/usuarios").then().statusCode(201);
        return entrar(tel, "clave-segura-9");
    }

    private static String base(String dueno, String nombre) {
        return usuario(dueno, nombre, "BASE");
    }

    private static Chofer choferEnServicio(String base, String nombre) {
        String tel = Clientes.telefonoNuevo();
        Map<?, ?> alta = como(base).body(Map.of("nombre", nombre, "telefono", tel)).when()
                .post(SITIO + "/choferes").then().statusCode(201).extract().as(Map.class);
        int id = ((Number) ((Map<?, ?>) alta.get("chofer")).get("id")).intValue();
        como(base).body(Map.of("numero", "R" + tel.substring(tel.length() - 6), "titularId", id, "activa", true))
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

    private static int pedir(String pasajero) {
        Map<String, Object> s = new HashMap<>();
        s.put("origen", "Centro");
        s.put("lat", 16.3283);
        s.put("lng", -96.5961);
        s.put("destino", "Barrio de San José");
        s.put("destinoLat", 16.3150);
        s.put("destinoLng", -96.6010);
        s.put("pasajeros", 1);
        return como(pasajero).body(s).when().post(PEDIR).then().statusCode(201).extract().path("id");
    }

    private static void ubicacion(Chofer c, double lat, double lng, double precision) {
        como(c.token()).body(Map.of("lat", lat, "lng", lng, "precision", precision)).when()
                .post("/api/chofer/ubicacion").then().statusCode(204);
    }

    @Test
    void laBaseVeElCaminoARecogerYElTrayectoABordo() {
        String dueno = Sesiones.dueno();
        String base = base(dueno, "Base ruta");
        Chofer toño = choferEnServicio(base, "Toño Ruta");
        String pasajero = probador(dueno, "Lupe Ruta");

        // Libre, sin viaje: no se anota ningún recorrido.
        ubicacion(toño, 16.3330, -96.5950, 10);
        int id = pedir(pasajero);
        como(dueno).when().get(SITIO + "/viajes/" + id + "/ruta").then().statusCode(200)
                .body("puntos", hasSize(0)).body("kmABordo", nullValue())
                .body("destinoLat", notNullValue());

        // Lo toma: se anota el camino a recoger. La segunda lectura, segundos después, se omite.
        como(toño.token()).when().post("/api/chofer/viajes/" + id + "/tomar").then().statusCode(200);
        ubicacion(toño, 16.3320, -96.5955, 10);
        ubicacion(toño, 16.3310, -96.5958, 10);
        como(toño.token()).body(Map.of("estado", "LLEGO")).when().post("/api/chofer/viajes/" + id + "/estado").then().statusCode(200);
        // Sube el pasajero. Una lectura con mucho error no cuenta; el primer punto a bordo se guarda aunque sea enseguida.
        como(toño.token()).body(Map.of("estado", "A_BORDO")).when().post("/api/chofer/viajes/" + id + "/estado").then().statusCode(200);
        ubicacion(toño, 16.3283, -96.5961, 500);
        ubicacion(toño, 16.3283, -96.5961, 8);

        // La base no la ve hasta que el presidente (o el administrador) se lo activa; ella no puede activarlo.
        como(base).when().get(SITIO + "/viajes/" + id + "/ruta").then().statusCode(403);
        como(base).when().get(SITIO).then().statusCode(200).body("veRuta", equalTo(false)).body("rutaBase", equalTo(false));
        como(base).body(Map.of("activo", true)).when().put(SITIO + "/ruta-base").then().statusCode(403);
        String presidente = usuario(dueno, "Presidente ruta", "ENCARGADO");
        como(presidente).when().get(SITIO).then().statusCode(200).body("veRuta", equalTo(true));
        como(presidente).when().get(SITIO + "/viajes/" + id + "/ruta").then().statusCode(200).body("puntos", hasSize(2));
        como(presidente).body(Map.of("activo", true)).when().put(SITIO + "/ruta-base").then().statusCode(200)
                .body("rutaBase", equalTo(true));
        como(base).when().get(SITIO + "/viajes/" + id + "/ruta").then().statusCode(200)
                .body("estado", equalTo("A_BORDO"))
                .body("puntos", hasSize(2))
                .body("puntos[0].aBordo", equalTo(false))
                .body("puntos[1].aBordo", equalTo(true))
                .body("kmABordo", equalTo(0.0f));

        // El administrador también; un viaje que no es del sitio no existe.
        como(dueno).when().get(SITIO + "/viajes/" + id + "/ruta").then().statusCode(200).body("puntos", hasSize(2));
        como(dueno).when().get(SITIO + "/viajes/999999999/ruta").then().statusCode(404);
        como(pasajero).when().get(SITIO + "/viajes/" + id + "/ruta").then().statusCode(403);

        como(toño.token()).body(Map.of("estado", "TERMINADO", "cobrado", 50)).when()
                .post("/api/chofer/viajes/" + id + "/estado").then().statusCode(200);
        // Terminado, ya no se anota nada más.
        ubicacion(toño, 16.3150, -96.6010, 8);
        como(base).when().get(SITIO + "/viajes/" + id + "/ruta").then().statusCode(200).body("puntos", hasSize(2));

        // Al apagarlo, la base deja de verla.
        como(dueno).body(Map.of("activo", false)).when().put(SITIO + "/ruta-base").then().statusCode(200)
                .body("rutaBase", equalTo(false));
        como(base).when().get(SITIO + "/viajes/" + id + "/ruta").then().statusCode(403);
    }

    @Test
    void soloGuardaUnPuntoCuandoElTaxiSeMueveOPasaElTiempo() {
        String dueno = Sesiones.dueno();
        String base = base(dueno, "Base ruta tiempos");
        Chofer meche = choferEnServicio(base, "Meche Ruta");
        String pasajero = probador(dueno, "Beto Ruta");
        int id = pedir(pasajero);
        como(meche.token()).when().post("/api/chofer/viajes/" + id + "/tomar").then().statusCode(200);
        como(meche.token()).body(Map.of("estado", "A_BORDO")).when().post("/api/chofer/viajes/" + id + "/estado").then().statusCode(200);

        Instant t0 = Instant.now().plus(Duration.ofMinutes(10));
        Ubicacion zocalo = Ubicacion.de(16.3283, -96.5961);
        Ubicacion cerca = Ubicacion.de(16.3284, -96.5961); // ~11 m
        Ubicacion cuadra = Ubicacion.de(16.3293, -96.5961); // ~110 m
        List<Boolean> guardo = QuarkusTransaction.requiringNew().call(() -> {
            Viaje v = Viaje.findById((long) id);
            return List.of(
                    RutaDelViaje.anotar(v, zocalo, 5, t0),
                    // 20 s después pero casi sin moverse: no.
                    RutaDelViaje.anotar(v, cerca, 5, t0.plusSeconds(20)),
                    // Una cuadra pero a los 5 s: no.
                    RutaDelViaje.anotar(v, cuadra, 5, t0.plusSeconds(5)),
                    // Una cuadra a los 20 s: sí.
                    RutaDelViaje.anotar(v, cuadra, 5, t0.plusSeconds(20)),
                    // Parado dos minutos: sí, para que se vea que sigue ahí.
                    RutaDelViaje.anotar(v, cuadra, 5, t0.plusSeconds(141)));
        });
        assertEquals(List.of(true, false, false, true, true), guardo);

        RutaDelViaje.Ruta r = QuarkusTransaction.requiringNew().call(() -> rutas.de(Viaje.findById((long) id)));
        assertEquals(0.1, r.kmABordo(), 1e-9);

        // A los 90 días se borran.
        long borrados = rutas.olvidar(t0.plus(Duration.ofDays(91)));
        assertTrue(borrados >= 3);
        assertFalse(QuarkusTransaction.requiringNew().call(() -> PuntoDeRuta.count("viaje.id", (long) id) > 0));
    }
}
