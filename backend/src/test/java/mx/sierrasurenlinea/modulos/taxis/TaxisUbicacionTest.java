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
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

/** Ubicación en vivo del chofer, tiempo de espera, mapa de la base y «el taxi viene a N min». */
@QuarkusTest
class TaxisUbicacionTest {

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

    /** Alta del chofer como titular de una unidad nueva y pase de lista: queda en servicio. */
    private static Chofer choferEnServicio(String base, String nombre) {
        String tel = Clientes.telefonoNuevo();
        Map<?, ?> alta = como(base).body(Map.of("nombre", nombre, "telefono", tel)).when()
                .post(SITIO + "/choferes").then().statusCode(201).extract().as(Map.class);
        int id = ((Number) ((Map<?, ?>) alta.get("chofer")).get("id")).intValue();
        como(base).body(Map.of("numero", "V" + tel.substring(tel.length() - 6), "titularId", id, "activa", true))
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

    private static Map<String, Object> solicitud() {
        Map<String, Object> s = new HashMap<>();
        s.put("origen", "Centro");
        s.put("origenReferencia", "Frente al kiosco");
        s.put("lat", 16.3285);
        s.put("lng", -96.5962);
        s.put("destino", "Barrio de San José");
        s.put("pasajeros", 2);
        return s;
    }

    private static Map<String, Object> motivo(String m) {
        Map<String, Object> x = new HashMap<>();
        x.put("motivo", m);
        return x;
    }

    @Test
    void elPasajeroVeElTaxiAcercarse() {
        String dueno = Sesiones.dueno();
        String telBase = Clientes.telefonoNuevo();
        como(dueno).body(Map.of("nombre", "Base mapa", "telefono", telBase, "contrasena", "clave-segura-9",
                "negocioSlug", "sitio-azteca", "rol", "BASE")).when().post("/api/admin/usuarios").then().statusCode(201);
        String base = entrar(telBase, "clave-segura-9");

        // Sin pase de lista no comparte ubicación.
        String telSin = Clientes.telefonoNuevo();
        Map<?, ?> alta = como(base).body(Map.of("nombre", "Sin Lista Mapa", "telefono", telSin)).when()
                .post(SITIO + "/choferes").then().statusCode(201).extract().as(Map.class);
        String sinLista = entrar(telSin, (String) alta.get("contrasena"));
        como(sinLista).body(Map.of("lat", 16.33, "lng", -96.59)).when().post("/api/chofer/ubicacion").then().statusCode(409);

        Chofer rosa = choferEnServicio(base, "Rosa Mapa");
        como(rosa.token()).body(Map.of("lat", 200, "lng", -96.59)).when().post("/api/chofer/ubicacion").then().statusCode(400);
        // A unos 200 m al norte del zócalo.
        como(rosa.token()).body(Map.of("lat", 16.3301, "lng", -96.5961, "precision", 12.4, "rumbo", 181.2, "velocidad", 4.5))
                .when().post("/api/chofer/ubicacion").then().statusCode(204);

        // La base la ve en el mapa.
        como(base).when().get(SITIO + "/mapa").then().statusCode(200)
                .body("find { it.chofer.id == " + rosa.id() + " }.vigente", equalTo(true))
                .body("find { it.chofer.id == " + rosa.id() + " }.estado", equalTo("EN_SERVICIO"))
                .body("find { it.chofer.id == " + rosa.id() + " }.unidad", notNullValue());

        // El pasajero ve cuánto tardaría el taxi libre más cercano.
        String pasajero = probador(dueno, "Pepe Mapa");
        como(pasajero).when().get("/api/clientes/taxis/sitios/sitio-azteca/espera?lat=16.3283&lng=-96.5961").then().statusCode(200)
                .body("libres", greaterThanOrEqualTo(1)).body("minutos", notNullValue()).body("distanciaKm", notNullValue());
        como(pasajero).when().get("/api/clientes/taxis/sitios/sitio-azteca/espera").then().statusCode(200)
                .body("minutos", nullValue());

        // Pide con origen y destino marcados en el mapa; Rosa lo toma.
        Map<String, Object> s = solicitud();
        s.put("lat", 16.3283);
        s.put("lng", -96.5961);
        s.put("destinoLat", 16.3150);
        s.put("destinoLng", -96.6010);
        int id = como(pasajero).body(s).when().post(PEDIR).then().statusCode(201)
                .body("destinoLat", notNullValue()).extract().path("id");
        como(rosa.token()).when().post("/api/chofer/viajes/" + id + "/tomar").then().statusCode(200);
        como(pasajero).when().get(VIAJES + id).then().statusCode(200)
                .body("taxi.lat", notNullValue()).body("taxi.rumbo", equalTo(181))
                .body("etaMinutos", greaterThanOrEqualTo(1)).body("distanciaKm", notNullValue());
        // Ya a bordo, el tiempo es al destino.
        como(rosa.token()).body(Map.of("estado", "A_BORDO")).when().post("/api/chofer/viajes/" + id + "/estado").then().statusCode(200);
        como(pasajero).when().get(VIAJES + id).then().body("etaMinutos", greaterThanOrEqualTo(2));
        como(rosa.token()).body(Map.of("estado", "TERMINADO", "cobrado", 50)).when()
                .post("/api/chofer/viajes/" + id + "/estado").then().statusCode(200);
        como(pasajero).when().get(VIAJES + id).then().body("taxi", nullValue());

        // Sale a comer: su ubicación deja de mostrarse y ya no la acepta.
        como(rosa.token()).body(Map.of("tipo", "COMIDA")).when().post("/api/chofer/estado").then().statusCode(200);
        como(base).when().get(SITIO + "/mapa").then().statusCode(200).body("chofer.id", not(hasItem(rosa.id())));
        como(rosa.token()).body(Map.of("lat", 16.33, "lng", -96.59)).when().post("/api/chofer/ubicacion").then().statusCode(409);
        como(rosa.token()).when().delete("/api/chofer/ubicacion").then().statusCode(204);
    }

    @Test
    void elMapaDeTaxisLibresLoActivaSoloElAdministradorYEsAproximado() {
        String dueno = Sesiones.dueno();
        String telBase = Clientes.telefonoNuevo();
        como(dueno).body(Map.of("nombre", "Base mapa pasajero", "telefono", telBase, "contrasena", "clave-segura-9",
                "negocioSlug", "sitio-azteca", "rol", "BASE")).when().post("/api/admin/usuarios").then().statusCode(201);
        String base = entrar(telBase, "clave-segura-9");
        String pasajero = probador(dueno, "Paty Mapa");
        String disponibles = "/api/clientes/taxis/disponibles";

        // Apagado: el sitio no aparece en el mapa del pasajero.
        como(dueno).body(Map.of("activo", false)).when().put(SITIO + "/mapa-pasajero").then().statusCode(200)
                .body("mapaPasajero", equalTo(false));
        como(pasajero).when().get(disponibles).then().statusCode(200)
                .body("sitios.slug", not(hasItem("sitio-azteca")))
                .body("taxis.sitio", not(hasItem("sitio-azteca")));

        // La base (y el presidente) no lo pueden activar.
        como(base).body(Map.of("activo", true)).when().put(SITIO + "/mapa-pasajero").then().statusCode(403);

        // Lo activa el administrador.
        como(dueno).body(Map.of("activo", true)).when().put(SITIO + "/mapa-pasajero").then().statusCode(200)
                .body("mapaPasajero", equalTo(true));
        como(base).when().get(SITIO).then().statusCode(200).body("mapaPasajero", equalTo(true));

        try {
            // Un chofer libre lejos del centro (cuadro solo para esta prueba).
            Chofer luz = choferEnServicio(base, "Luz Mapa");
            como(luz.token()).body(Map.of("lat", 16.40071, "lng", -96.70093)).when().post("/api/chofer/ubicacion")
                    .then().statusCode(204);

            // El pasajero lo ve en el centro del cuadro de ~250 m, sin nombre ni unidad.
            Map<?, ?> cuadro = como(pasajero).when().get(disponibles).then().statusCode(200)
                    .body("metros", equalTo(250))
                    .body("sitios.find { it.slug == 'sitio-azteca' }.libres", greaterThanOrEqualTo(1))
                    .body("taxis.lat", not(hasItem(16.40071f)))
                    .extract().path("taxis.find { it.sitio == 'sitio-azteca' && it.lat == 16.40125f }");
            org.junit.jupiter.api.Assertions.assertNotNull(cuadro, "El taxi debe salir en el centro del cuadro");
            org.junit.jupiter.api.Assertions.assertEquals(-96.70125, ((Number) cuadro.get("lng")).doubleValue(), 1e-4);
            org.junit.jupiter.api.Assertions.assertEquals(1, ((Number) cuadro.get("taxis")).intValue());
            org.junit.jupiter.api.Assertions.assertEquals(java.util.Set.of("sitio", "lat", "lng", "taxis"), cuadro.keySet());

            // Filtro por sitio: con otro sitio no salen los de Azteca, pero la lista de sitios sigue completa.
            como(pasajero).when().get(disponibles + "?sitio=otro-sitio").then().statusCode(200)
                    .body("taxis.sitio", not(hasItem("sitio-azteca")))
                    .body("sitios.slug", hasItem("sitio-azteca"));
            como(pasajero).when().get(disponibles + "?sitio=sitio-azteca").then().statusCode(200)
                    .body("taxis.sitio", everyItem(equalTo("sitio-azteca")));

            // Al salir a comer deja de estar libre y desaparece del mapa.
            Map<String, Object> comida = new HashMap<>();
            comida.put("tipo", "COMIDA");
            comida.put("motivo", null);
            como(luz.token()).body(comida).when().post("/api/chofer/estado").then().statusCode(200);
            como(pasajero).when().get(disponibles).then().statusCode(200)
                    .body("taxis.find { it.sitio == 'sitio-azteca' && it.lat == 16.40125f }", nullValue());
        } finally {
            como(dueno).body(Map.of("activo", false)).when().put(SITIO + "/mapa-pasajero").then().statusCode(200);
        }
    }
}
