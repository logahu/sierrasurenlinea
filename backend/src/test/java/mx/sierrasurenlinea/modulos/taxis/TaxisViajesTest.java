package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

/** Viajes: el pasajero pide, el chofer toma o la base asigna, llegó, a bordo, terminado; mensajes y cancelaciones. */
@QuarkusTest
class TaxisViajesTest {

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

    /** Programa de lealtad del sitio (sellos y 1 punto por cada $10) para probar que los viajes suman. */
    private static void lealtadDelSitio(String dueno, boolean activo) {
        Map<String, Object> c = new HashMap<>();
        c.put("activo", activo);
        c.put("sellosActivo", true);
        c.put("sellosMeta", 10);
        c.put("puntosActivo", true);
        c.put("pesosPorPunto", 10);
        c.put("terminos", "Prueba de lealtad en viajes.");
        como(dueno).body(c).when().put("/api/admin/negocios/sitio-azteca/lealtad").then().statusCode(200);
    }

    @org.junit.jupiter.api.AfterEach
    void apagarLealtad() {
        lealtadDelSitio(Sesiones.dueno(), false);
    }

    @Test
    void elPasajeroPideElChoferLlegaYTermina() {
        String dueno = Sesiones.dueno();
        String telBase = Clientes.telefonoNuevo();
        como(dueno).body(Map.of("nombre", "Base viajes", "telefono", telBase, "contrasena", "clave-segura-9",
                "negocioSlug", "sitio-azteca", "rol", "BASE")).when().post("/api/admin/usuarios").then().statusCode(201);
        String base = entrar(telBase, "clave-segura-9");
        Chofer ana = choferEnServicio(base, "Ana Viajes");
        Chofer beto = choferEnServicio(base, "Beto Viajes");

        // Sitio Azteca está en pruebas: un cliente normal no lo ve; un probador sí.
        como(Clientes.nuevo("Cliente normal")).body(solicitud()).when().post(PEDIR).then().statusCode(404);
        String pasajero = probador(dueno, "Paty Pasajera");
        lealtadDelSitio(dueno, true);

        int id = como(pasajero).body(solicitud()).when().post(PEDIR).then().statusCode(201)
                .body("estado", equalTo("SOLICITADO")).body("folio", notNullValue())
                .body("pasajeros", equalTo(2)).body("chofer", nullValue()).body("prueba", equalTo(true))
                .extract().path("id");
        // Un viaje a la vez.
        como(pasajero).body(solicitud()).when().post(PEDIR).then().statusCode(409);
        como(pasajero).when().get(VIAJES + "activo").then().statusCode(200).body("id", equalTo(id));

        // Los choferes en servicio lo ven; el pasajero escribe.
        como(ana.token()).when().get("/api/chofer/viajes").then().statusCode(200)
                .body("puedeTomar", equalTo(true)).body("disponibles.id", hasItem(id));
        como(pasajero).body(Map.of("texto", "Estoy en la esquina")).when().post(VIAJES + id + "/mensajes")
                .then().statusCode(200).body("mensajes", hasSize(1)).body("mensajes[0].de", equalTo("PASAJERO"));

        // Ana lo toma; Beto ya no puede.
        como(ana.token()).when().post("/api/chofer/viajes/" + id + "/tomar").then().statusCode(200)
                .body("enCurso.id", equalTo(id)).body("enCurso.estado", equalTo("ASIGNADO"))
                .body("enCurso.pasajero.nombre", equalTo("Paty Pasajera")).body("puedeTomar", equalTo(false));
        como(beto.token()).when().post("/api/chofer/viajes/" + id + "/tomar").then().statusCode(409);
        // El pasajero ve al chofer y su unidad (sin el teléfono del chofer).
        como(pasajero).when().get(VIAJES + id).then().statusCode(200)
                .body("chofer.nombre", equalTo("Ana Viajes")).body("chofer.telefono", nullValue())
                .body("unidad.numero", notNullValue());
        // Con viaje en curso no sale a comer; en el pase de lista aparece en viaje.
        como(ana.token()).body(Map.of("tipo", "COMIDA")).when().post("/api/chofer/estado").then().statusCode(409);
        como(base).when().get(SITIO + "/lista").then().statusCode(200)
                .body("find { it.chofer?.id == " + ana.id() + " }.enViaje", notNullValue());

        // La base se lo pasa a Beto.
        como(base).body(Map.of("choferId", beto.id())).when().put(SITIO + "/viajes/" + id + "/chofer").then().statusCode(200)
                .body("activos.find { it.id == " + id + " }.chofer.nombre", equalTo("Beto Viajes"));
        como(ana.token()).when().get("/api/chofer/viajes").then().body("enCurso", nullValue());

        // Beto llega, sube el pasajero (ya no puede cancelar) y termina cobrando $55.
        como(beto.token()).body(Map.of("estado", "LLEGO")).when().post("/api/chofer/viajes/" + id + "/estado")
                .then().statusCode(200).body("enCurso.estado", equalTo("LLEGO"));
        como(beto.token()).body(Map.of("estado", "TERMINADO")).when().post("/api/chofer/viajes/" + id + "/estado")
                .then().statusCode(409);
        como(beto.token()).body(Map.of("estado", "A_BORDO")).when().post("/api/chofer/viajes/" + id + "/estado")
                .then().statusCode(200);
        como(pasajero).body(motivo(null)).when().post(VIAJES + id + "/cancelar").then().statusCode(409);
        como(beto.token()).body(Map.of("estado", "TERMINADO", "cobrado", 55)).when().post("/api/chofer/viajes/" + id + "/estado")
                .then().statusCode(200).body("enCurso", nullValue());
        Number cobrado = como(pasajero).when().get(VIAJES + id).then().statusCode(200)
                .body("estado", equalTo("TERMINADO")).extract().path("cobrado");
        org.junit.jupiter.api.Assertions.assertEquals(55.0, cobrado.doubleValue(), 0.001);
        // Terminar el viaje lo entrega: el programa de lealtad (si está activo) suma por evento, sin que taxis lo llame.
        org.junit.jupiter.api.Assertions.assertTrue(io.quarkus.narayana.jta.QuarkusTransaction.requiringNew().call(() ->
                mx.sierrasurenlinea.modulos.lealtad.MovimientoLealtad.count("pedido.id = ?1", (long) id) > 0));
        como(pasajero).when().get(VIAJES + "activo").then().statusCode(204);
        como(pasajero).body(Map.of("texto", "Gracias")).when().post(VIAJES + id + "/mensajes").then().statusCode(409);

        // El viaje no se cambia desde Pedidos.
        como(dueno).body(Map.of("estado", "CANCELADO")).when().put("/api/admin/pedidos/" + id + "/estado").then().statusCode(409);

        // Otro viaje: Ana lo toma y lo suelta (con motivo); vuelve a estar libre y el pasajero lo cancela.
        int otro = como(pasajero).body(solicitud()).when().post(PEDIR).then().statusCode(201).extract().path("id");
        como(ana.token()).when().post("/api/chofer/viajes/" + otro + "/tomar").then().statusCode(200);
        como(ana.token()).body(motivo(" ")).when().post("/api/chofer/viajes/" + otro + "/soltar").then().statusCode(400);
        como(ana.token()).body(motivo("Se me ponchó una llanta")).when().post("/api/chofer/viajes/" + otro + "/soltar")
                .then().statusCode(200).body("enCurso", nullValue());
        como(pasajero).when().get(VIAJES + otro).then().body("estado", equalTo("SOLICITADO")).body("chofer", nullValue());
        como(pasajero).body(motivo("Ya no lo necesito")).when().post(VIAJES + otro + "/cancelar").then().statusCode(200)
                .body("estado", equalTo("CANCELADO")).body("canceladoPor", equalTo("PASAJERO"));

        // Uno más: la base lo cancela (con motivo).
        int tercero = como(pasajero).body(solicitud()).when().post(PEDIR).then().statusCode(201).extract().path("id");
        como(base).body(motivo(null)).when().post(SITIO + "/viajes/" + tercero + "/cancelar").then().statusCode(400);
        como(base).body(motivo("No hay unidades libres")).when().post(SITIO + "/viajes/" + tercero + "/cancelar")
                .then().statusCode(200).body("deHoy.id", hasItem(tercero));
        como(pasajero).when().get(VIAJES + tercero).then().body("canceladoPor", equalTo("BASE"))
                .body("motivoCancelacion", equalTo("No hay unidades libres"));

        // Todo queda en el historial.
        List<String> acciones = como(dueno).when().get("/api/admin/historial?entidad=VIAJE").then().statusCode(200)
                .extract().path("renglones.accion");
        org.hamcrest.MatcherAssert.assertThat(acciones, hasItem(containsString("Ana Viajes tomó el viaje")));
        org.hamcrest.MatcherAssert.assertThat(acciones, hasItem(containsString("Reasignó el viaje")));
        org.hamcrest.MatcherAssert.assertThat(acciones, hasItem(containsString("terminado")));
    }
}
