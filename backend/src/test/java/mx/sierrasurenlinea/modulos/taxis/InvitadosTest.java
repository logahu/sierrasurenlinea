package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import mx.sierrasurenlinea.plataforma.comun.Hora;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Pedir taxi sin cuenta: qué puede y qué no puede un invitado. */
@QuarkusTest
class InvitadosTest {

    private static final String SITIO = "/api/admin/negocios/sitio-azteca/taxis";
    private static final String PEDIR = "/api/taxis/invitado/sitios/sitio-azteca/viajes";

    @Inject
    Invitados invitados;

    private String dueno;
    private Long negocioId;
    private String estadoAntes;

    @BeforeEach
    void sitioPublicoConInvitados() {
        dueno = Sesiones.dueno();
        QuarkusTransaction.requiringNew().run(() -> {
            Negocio n = Negocio.porSlug("sitio-azteca").orElseThrow();
            negocioId = n.id;
            estadoAntes = n.estado;
            n.estado = "PUBLICO";
        });
        noche(false);
        activar(true);
        invitados.porIp.olvidar();
        invitados.porTelefono.olvidar();
    }

    @AfterEach
    void comoEstaba() {
        activar(false);
        QuarkusTransaction.requiringNew().run(() -> {
            Negocio.<Negocio>findById(negocioId).estado = estadoAntes;
            TaxiSitio t = TaxiSitio.findById(negocioId);
            t.nocturnoInicio = TaxiSitio.FIN;
            t.nocturnoFin = TaxiSitio.INICIO;
            Viaje.update("estado = ?1, cancelado = ?2 where negocio.id = ?3 and estado in ?4", Viaje.CANCELADO, Instant.now(),
                    negocioId, Viaje.ACTIVOS);
            MovimientoAsistencia.delete("negocio.id", negocioId);
            ChoferDia.delete("unidad.id in (select u.id from TaxiUnidad u where u.negocio.id = ?1)", negocioId);
        });
    }

    /** El horario nocturno alrededor de ahora, o lejos: así la prueba no depende de la hora en que corre. */
    private void noche(boolean ahora) {
        LocalTime h = Hora.ahora().toLocalTime().withSecond(0).withNano(0);
        QuarkusTransaction.requiringNew().run(() -> {
            TaxiSitio t = TaxiSitio.de(Negocio.findById(negocioId));
            t.nocturnoInicio = ahora ? h.minusHours(1) : h.plusHours(2);
            t.nocturnoFin = ahora ? h.plusHours(1) : h.plusHours(3);
        });
    }

    private void activar(boolean si) {
        como(dueno).body(Map.of("activo", si)).when().put(SITIO + "/invitados").then().statusCode(200).body("invitados", equalTo(si));
    }

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    private static RequestSpecification clave(String clave) {
        return given().contentType(ContentType.JSON).header("X-Viaje", clave);
    }

    private static Map<String, Object> viaje() {
        Map<String, Object> v = new HashMap<>();
        v.put("origen", "Centro");
        v.put("lat", 16.3285);
        v.put("lng", -96.5962);
        v.put("destino", "Barrio de San José");
        v.put("destinoLat", 16.33);
        v.put("destinoLng", -96.59);
        return v;
    }

    private static ValidatableResponse pide(String tel, Map<String, Object> viaje) {
        return given().contentType(ContentType.JSON).body(Map.of("nombre", "Inés Invitada", "telefono", tel, "acepta", true, "viaje", viaje))
                .when().post(PEDIR).then();
    }

    private String chofer() {
        String tel = Clientes.telefonoNuevo();
        Map<?, ?> alta = como(dueno).body(Map.of("nombre", "Chofer de invitados", "telefono", tel)).when()
                .post(SITIO + "/choferes").then().statusCode(201).extract().as(Map.class);
        int id = ((Number) ((Map<?, ?>) alta.get("chofer")).get("id")).intValue();
        como(dueno).body(Map.of("numero", "I" + tel.substring(4), "titularId", id, "activa", true)).when()
                .post(SITIO + "/unidades").then().statusCode(201);
        como(dueno).body(Map.of("tipo", "LLEGADA")).when().post(SITIO + "/lista/" + id).then().statusCode(200);
        return given().contentType(ContentType.JSON).body(Map.of("correo", tel, "contrasena", alta.get("contrasena")))
                .when().post("/api/auth/entrar").then().statusCode(200).extract().path("token");
    }

    private static void avanza(String chofer, int viaje, String... estados) {
        como(chofer).when().post("/api/chofer/viajes/" + viaje + "/tomar").then().statusCode(200);
        for (String e : estados) {
            como(chofer).body(Map.of("estado", e)).when().post("/api/chofer/viajes/" + viaje + "/estado").then().statusCode(200);
        }
    }

    @Test
    void pideYSigueSuViajeSoloConSuClave() {
        var r = pide(Clientes.telefonoNuevo(), viaje()).statusCode(201).body("viaje.invitado", equalTo(true)).extract();
        String clave = r.path("clave");
        int id = r.path("viaje.id");
        given().when().get("/api/taxis/invitado/viaje").then().statusCode(404);
        clave("otra-clave").when().get("/api/taxis/invitado/viaje").then().statusCode(404);

        String chofer = chofer();
        avanza(chofer, id);
        clave(clave).when().get("/api/taxis/invitado/viaje").then().statusCode(200)
                .body("estado", equalTo("ASIGNADO")).body("chofer.nombre", notNullValue()).body("chofer.telefono", nullValue());
        clave(clave).body(Map.of("texto", "Ya salgo")).when().post("/api/taxis/invitado/viaje/mensajes").then()
                .statusCode(200).body("mensajes", hasSize(1));
        clave(clave).body(Map.of()).when().post("/api/taxis/invitado/viaje/cancelar").then().statusCode(200)
                .body("estado", equalTo("CANCELADO"));
        // Un día después ya no se ve.
        QuarkusTransaction.requiringNew().run(() -> Viaje.<Viaje>findById((long) id).cancelado = Instant.now().minusSeconds(90_000));
        clave(clave).when().get("/api/taxis/invitado/viaje").then().statusCode(404);
    }

    @Test
    void apagadoNoSePuedeYLaBaseNoLoCambia() {
        activar(false);
        given().when().get("/api/taxis/invitado/sitios/sitio-azteca").then().body("activo", equalTo(false));
        pide(Clientes.telefonoNuevo(), viaje()).statusCode(403);
        // Un sitio en pruebas no existe para quien no tiene cuenta.
        activar(true);
        QuarkusTransaction.requiringNew().run(() -> Negocio.<Negocio>findById(negocioId).estado = "PRUEBAS");
        pide(Clientes.telefonoNuevo(), viaje()).statusCode(404);
    }

    @Test
    void lasLimitaciones() {
        String tel = Clientes.telefonoNuevo();
        given().contentType(ContentType.JSON).body(Map.of("nombre", "Sin aceptar", "telefono", tel, "acepta", false, "viaje", viaje()))
                .when().post(PEDIR).then().statusCode(400);
        pide("123", viaje()).statusCode(400).body("mensaje", containsString("10 dígitos"));
        Map<String, Object> v = viaje();
        v.put("programadoPara", Instant.now().plusSeconds(7200).toString());
        pide(tel, v).statusCode(403).body("mensaje", containsString("programar"));
        v = viaje();
        v.put("destinoLat", 17.06); // Oaxaca de Juárez
        v.put("destinoLng", -96.72);
        pide(tel, v).statusCode(403).body("mensaje", containsString("15 km"));
        v = viaje();
        v.remove("destinoLat");
        v.remove("destinoLng");
        v.put("destino", "Un lugar que nadie conoce");
        pide(tel, v).statusCode(400).body("mensaje", containsString("Marca en el mapa"));

        pide(tel, viaje()).statusCode(201);
        pide("+52 " + tel, viaje()).statusCode(409);

        noche(true);
        pide(Clientes.telefonoNuevo(), viaje()).statusCode(403).body("mensaje", containsString("necesita una cuenta"));
    }

    @Test
    void conDosPlantonesNecesitaCuenta() {
        String tel = Clientes.telefonoNuevo();
        String chofer = chofer();
        for (int i = 0; i < 2; i++) {
            int id = pide(tel, viaje()).statusCode(201).extract().path("viaje.id");
            avanza(chofer, id, "LLEGO");
            como(chofer).body(Map.of("motivo", "No salió")).when().post("/api/chofer/viajes/" + id + "/cancelar").then().statusCode(200);
        }
        pide(tel, viaje()).statusCode(403).body("mensaje", containsString("nadie salió"));
    }

    @Test
    void siCreaSuCuentaElViajeEsSuyo() {
        String tel = Clientes.telefonoNuevo();
        var r = pide(tel, viaje()).statusCode(201).extract();
        String clave = r.path("clave");
        int id = r.path("viaje.id");
        avanza(chofer(), id, "LLEGO", "A_BORDO", "TERMINADO");

        como(Clientes.nuevo("Otra persona")).header("X-Viaje", clave).when().post("/api/clientes/taxis/invitado/sumar")
                .then().statusCode(409);
        String cuenta = Clientes.registrar("Inés Invitada", tel, "clave-cliente-1");
        como(cuenta).header("X-Viaje", clave).when().post("/api/clientes/taxis/invitado/sumar").then().statusCode(200);
        como(cuenta).when().get("/api/clientes/taxis/viajes/" + id).then().statusCode(200);
        clave(clave).when().get("/api/taxis/invitado/viaje").then().statusCode(404);
    }

    @Test
    void alosNoventaDiasSeOlvidanSusDatos() {
        String tel = Clientes.telefonoNuevo();
        int id = pide(tel, viaje()).statusCode(201).extract().path("viaje.id");
        QuarkusTransaction.requiringNew().run(() -> {
            Viaje v = Viaje.findById((long) id);
            v.estado = Viaje.TERMINADO;
            v.terminado = Instant.now();
        });
        invitados.olvidar(Instant.now().plusSeconds(89L * 86_400));
        assertEquals(tel, QuarkusTransaction.requiringNew().call(() -> Viaje.<Viaje>findById((long) id).pedido.clienteTelefono));
        invitados.olvidar(Instant.now().plusSeconds(91L * 86_400));
        QuarkusTransaction.requiringNew().run(() -> {
            Viaje v = Viaje.findById((long) id);
            assertEquals("-", v.pedido.clienteTelefono);
            assertEquals("Cliente eliminado", v.pedido.clienteNombre);
            assertNull(v.origenLat);
            assertEquals(0, mx.sierrasurenlinea.plataforma.historial.Bitacora.count("accion like ?1 and entidadId = ?2", "%Inés%", (long) id));
        });
    }
}
