package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import mx.sierrasurenlinea.plataforma.comun.Ubicacion;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Botón SOS: lo activan el pasajero o el chofer, avisa a la base y la otra parte no se entera. */
@QuarkusTest
class SosTest {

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

    private static String usuario(String dueno, String nombre, String rol) {
        String tel = Clientes.telefonoNuevo();
        como(dueno).body(Map.of("nombre", nombre, "telefono", tel, "contrasena", "clave-segura-9",
                "negocioSlug", "sitio-azteca", "rol", rol)).when().post("/api/admin/usuarios").then().statusCode(201);
        return entrar(tel, "clave-segura-9");
    }

    private static Chofer choferEnServicio(String base, String nombre) {
        String tel = Clientes.telefonoNuevo();
        Map<?, ?> alta = como(base).body(Map.of("nombre", nombre, "telefono", tel)).when()
                .post(SITIO + "/choferes").then().statusCode(201).extract().as(Map.class);
        int id = ((Number) ((Map<?, ?>) alta.get("chofer")).get("id")).intValue();
        como(base).body(Map.of("numero", "S" + tel.substring(tel.length() - 6), "titularId", id, "activa", true))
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
        s.put("pasajeros", 1);
        return como(pasajero).body(s).when().post(PEDIR).then().statusCode(201).extract().path("id");
    }

    @Test
    void elPasajeroPideAyudaYSoloLoSabenLaBaseYElPresidente() {
        String dueno = Sesiones.dueno();
        String base = usuario(dueno, "Base SOS", "BASE");
        Chofer chofer = choferEnServicio(base, "Chofer SOS");
        String pasajero = probador(dueno, "Pasajera SOS");
        int id = pedir(pasajero);

        // Sin chofer todavía no hay SOS: que llame al 911.
        como(pasajero).body(Map.of()).when().post(VIAJES + id + "/sos").then().statusCode(409);

        como(chofer.token()).when().post("/api/chofer/viajes/" + id + "/tomar").then().statusCode(200);
        como(chofer.token()).body(Map.of("lat", 16.3301, "lng", -96.5961)).when().post("/api/chofer/ubicacion").then().statusCode(204);
        // Sin SOS la base no ve la ruta (el presidente no se lo activó).
        como(base).when().get(SITIO + "/viajes/" + id + "/ruta").then().statusCode(403);

        como(pasajero).body(Map.of("lat", 16.3290, "lng", -96.5970)).when().post(VIAJES + id + "/sos").then().statusCode(200)
                .body("sos.estado", equalTo("ACTIVA"));
        // Tocarlo otra vez no duplica la alerta.
        como(pasajero).body(Map.of()).when().post(VIAJES + id + "/sos").then().statusCode(200);

        // La base la ve con a quién llamar y dónde va el taxi.
        Map<?, ?> alerta = como(base).when().get(SITIO + "/viajes").then().statusCode(200)
                .extract().path("sos.find { it.viajeId == " + id + " }");
        assertEquals("PASAJERO", alerta.get("quien"));
        assertEquals("Chofer SOS", alerta.get("chofer"));
        assertEquals(16.3301, ((Number) alerta.get("lat")).doubleValue(), 1e-6);
        org.junit.jupiter.api.Assertions.assertNotNull(alerta.get("telefonoPasajero"));
        assertEquals(1L, como(base).when().get(SITIO + "/viajes").then().extract()
                .<List<?>>path("sos.findAll { it.viajeId == " + id + " }").size());
        // Con el SOS, la base sí ve la ruta de ese viaje.
        como(base).when().get(SITIO + "/viajes/" + id + "/ruta").then().statusCode(200);

        // El chofer no se entera.
        como(chofer.token()).when().get("/api/chofer/viajes").then().statusCode(200)
                .body("sos", nullValue()).body("enCurso.sos", nullValue());

        // La base la atiende con una nota; sin nota no.
        int alertaId = ((Number) alerta.get("id")).intValue();
        Map<String, Object> sinNota = new HashMap<>();
        sinNota.put("nota", " ");
        como(base).body(sinNota).when().put(SITIO + "/sos/" + alertaId).then().statusCode(400);
        como(base).body(Map.of("nota", "Se le llamó a la pasajera; todo bien.")).when().put(SITIO + "/sos/" + alertaId)
                .then().statusCode(200).body("id", not(hasItem(alertaId)));
        como(pasajero).when().get(VIAJES + id).then().statusCode(200).body("sos", nullValue());
        // Atenderla dos veces no falla.
        como(base).body(Map.of("nota", "Otra vez")).when().put(SITIO + "/sos/" + alertaId).then().statusCode(200);
        // La base sigue viendo la ruta de ese viaje (tuvo SOS).
        como(base).when().get(SITIO + "/viajes/" + id + "/ruta").then().statusCode(200);
    }

    @Test
    void elChoferPideAyudaYLaCancelaSiFueUnError() {
        String dueno = Sesiones.dueno();
        String base = usuario(dueno, "Base SOS chofer", "BASE");
        String presidente = PresidenteAzteca.token(dueno);
        Chofer chofer = choferEnServicio(base, "Chofer SOS 2");
        String pasajero = probador(dueno, "Pasajero SOS 2");
        int id = pedir(pasajero);
        como(chofer.token()).when().post("/api/chofer/viajes/" + id + "/tomar").then().statusCode(200);
        como(chofer.token()).body(Map.of("estado", "A_BORDO")).when().post("/api/chofer/viajes/" + id + "/estado").then().statusCode(200);

        como(chofer.token()).body(Map.of("lat", 16.3283, "lng", -96.5961)).when().post("/api/chofer/viajes/" + id + "/sos")
                .then().statusCode(200).body("sos.estado", equalTo("ACTIVA"));
        // El presidente la ve; el pasajero no.
        como(presidente).when().get(SITIO + "/viajes").then().statusCode(200)
                .body("sos.find { it.viajeId == " + id + " }.quien", equalTo("CHOFER"));
        como(pasajero).when().get(VIAJES + id).then().statusCode(200).body("sos", nullValue());

        // Mientras está activa, la ruta se anota cada 5 s aunque el taxi no se mueva.
        Instant t0 = Instant.now().plusSeconds(60);
        Ubicacion aqui = Ubicacion.de(16.3283, -96.5961);
        List<Boolean> guardo = QuarkusTransaction.requiringNew().call(() -> {
            Viaje v = Viaje.findById((long) id);
            return List.of(RutaDelViaje.anotar(v, aqui, 5, t0), RutaDelViaje.anotar(v, aqui, 5, t0.plusSeconds(3)),
                    RutaDelViaje.anotar(v, aqui, 5, t0.plusSeconds(6)));
        });
        assertEquals(List.of(true, false, true), guardo);

        // Fue un error: la cancela él mismo y deja de estar activa.
        como(chofer.token()).when().post("/api/chofer/viajes/" + id + "/sos/cancelar").then().statusCode(200)
                .body("sos", nullValue());
        como(base).when().get(SITIO + "/viajes").then().statusCode(200).body("sos.viajeId", not(hasItem(id)));

        // Otro chofer no puede activarla en un viaje que no es suyo.
        Chofer otro = choferEnServicio(base, "Chofer SOS 3");
        como(otro.token()).body(Map.of()).when().post("/api/chofer/viajes/" + id + "/sos").then().statusCode(404);
        // Ni otro pasajero.
        String ajeno = probador(dueno, "Ajeno SOS");
        como(ajeno).body(Map.of()).when().post(VIAJES + id + "/sos").then().statusCode(404);
        como(base).when().get(SITIO + "/viajes/" + id + "/ruta").then().statusCode(200).body("puntos", notNullValue());
    }
}
