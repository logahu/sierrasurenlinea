package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

/** Calificar el viaje y levantar quejas con folio: quién puede y quién las ve. */
@QuarkusTest
class OpinionesTest {

    private static final String SITIO = "/api/admin/negocios/sitio-azteca/taxis";
    private static final String MIS = "/api/clientes/taxis";

    private String dueno;
    private Long negocioId;
    private String estadoAntes;

    @BeforeEach
    void sitioPublico() {
        dueno = Sesiones.dueno();
        QuarkusTransaction.requiringNew().run(() -> {
            Negocio n = Negocio.porSlug("sitio-azteca").orElseThrow();
            negocioId = n.id;
            estadoAntes = n.estado;
            n.estado = "PUBLICO";
        });
    }

    @AfterEach
    void comoEstaba() {
        QuarkusTransaction.requiringNew().run(() -> {
            Negocio.<Negocio>findById(negocioId).estado = estadoAntes;
            MovimientoAsistencia.delete("negocio.id", negocioId);
            ChoferDia.delete("unidad.id in (select u.id from TaxiUnidad u where u.negocio.id = ?1)", negocioId);
        });
    }

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    private record Chofer(int id, String token) {
    }

    private Chofer chofer(String nombre) {
        String tel = Clientes.telefonoNuevo();
        Map<?, ?> alta = como(dueno).body(Map.of("nombre", nombre, "telefono", tel)).when()
                .post(SITIO + "/choferes").then().statusCode(201).extract().as(Map.class);
        int id = ((Number) ((Map<?, ?>) alta.get("chofer")).get("id")).intValue();
        como(dueno).body(Map.of("numero", "C" + tel.substring(4), "titularId", id, "activa", true)).when()
                .post(SITIO + "/unidades").then().statusCode(201);
        como(dueno).body(Map.of("tipo", "LLEGADA")).when().post(SITIO + "/lista/" + id).then().statusCode(200);
        return new Chofer(id, given().contentType(ContentType.JSON).body(Map.of("correo", tel, "contrasena", alta.get("contrasena")))
                .when().post("/api/auth/entrar").then().statusCode(200).extract().path("token"));
    }

    /** Un viaje de esa cuenta con ese chofer, llevado hasta el estado que se pida. */
    private int viaje(String cuenta, Chofer c, String... estados) {
        int id = como(cuenta).body(Map.of("origen", "Centro", "destino", "Barrio de San José")).when()
                .post(MIS + "/sitios/sitio-azteca/viajes").then().statusCode(201).extract().path("id");
        como(c.token()).when().post("/api/chofer/viajes/" + id + "/tomar").then().statusCode(200);
        for (String e : estados) {
            como(c.token()).body(Map.of("estado", e)).when().post("/api/chofer/viajes/" + id + "/estado").then().statusCode(200);
        }
        return id;
    }

    private static ValidatableResponse califica(String cuenta, int viaje, int estrellas, String comentario) {
        Map<String, Object> m = new HashMap<>();
        m.put("estrellas", estrellas);
        m.put("comentario", comentario);
        return como(cuenta).body(m).when().post(MIS + "/viajes/" + viaje + "/calificacion").then();
    }

    @Test
    void seCalificaUnaVezYSoloAlTerminar() {
        Chofer c = chofer("Chofer Calificado");
        String cuenta = Clientes.nuevo("Paty Califica");
        int id = viaje(cuenta, c);
        califica(cuenta, id, 5, null).statusCode(409).body("mensaje", containsString("termine"));
        como(c.token()).body(Map.of("estado", "A_BORDO")).when().post("/api/chofer/viajes/" + id + "/estado").then().statusCode(200);
        como(c.token()).body(Map.of("estado", "TERMINADO")).when().post("/api/chofer/viajes/" + id + "/estado").then().statusCode(200);

        como(cuenta).when().get(MIS + "/viajes/por-calificar").then().statusCode(200).body("id", equalTo(id));
        califica(cuenta, id, 6, null).statusCode(400);
        califica(Clientes.nuevo("Otra"), id, 1, null).statusCode(404);
        califica(cuenta, id, 4, " Muy amable ").statusCode(200).body("calificacion", equalTo(4));
        califica(cuenta, id, 1, null).statusCode(409);
        como(cuenta).when().get(MIS + "/viajes/por-calificar").then().statusCode(204);
        como(cuenta).when().get("/api/clientes/yo/datos").then()
                .body("opinionesDeTaxis.calificaciones[0].comentario", equalTo("Muy amable"));

        // A los 7 días ya no.
        int viejo = viaje(cuenta, c, "A_BORDO", "TERMINADO");
        QuarkusTransaction.requiringNew().run(() -> Viaje.<Viaje>findById((long) viejo).terminado = Instant.now().minusSeconds(8 * 86_400));
        califica(cuenta, viejo, 5, null).statusCode(409);
    }

    @Test
    void misViajesTraeLosCerradosDeCadaCuenta() {
        Chofer c = chofer("Chofer De Siempre");
        String cuenta = Clientes.nuevo("Mily Viajera");
        String mis = MIS + "/sitios/sitio-azteca/viajes";
        int id = viaje(cuenta, c, "A_BORDO", "TERMINADO");
        int cancelado = viaje(cuenta, c);
        // El pasajero ve quién va por él y su unidad, sin ningún teléfono de los choferes.
        String datos = como(cuenta).when().get(MIS + "/viajes/activo").then().statusCode(200)
                .body("chofer.nombre", equalTo("Chofer De Siempre")).body("chofer.telefono", nullValue())
                .body("unidad.numero", notNullValue()).body("unidad.titular", nullValue()).extract().asString();
        String telefono = QuarkusTransaction.requiringNew().call(() ->
                mx.sierrasurenlinea.plataforma.seguridad.Usuario.<mx.sierrasurenlinea.plataforma.seguridad.Usuario>findById((long) c.id()).telefono);
        org.junit.jupiter.api.Assertions.assertFalse(datos.contains(telefono));
        // El que sigue en curso no sale todavía.
        como(cuenta).when().get(mis).then().statusCode(200).body("total", equalTo(1)).body("viajes.id", equalTo(java.util.List.of(id)));
        como(cuenta).body(Map.of("motivo", "Ya no salgo")).when().post(MIS + "/viajes/" + cancelado + "/cancelar").then().statusCode(200);

        como(cuenta).when().get(mis).then().body("viajes.id", equalTo(java.util.List.of(cancelado, id)))
                .body("viajes[0].canceladoPor", equalTo("PASAJERO")).body("viajes[0].costo", nullValue())
                .body("viajes[0].puedeCalificar", equalTo(false))
                .body("viajes[1].origen", equalTo("Centro")).body("viajes[1].destino", equalTo("Barrio de San José"))
                .body("viajes[1].chofer.nombre", equalTo("Chofer De Siempre")).body("viajes[1].chofer.telefono", nullValue())
                .body("viajes[1].taxi.numero", notNullValue()).body("viajes[1].puedeCalificar", equalTo(true));
        califica(cuenta, id, 5, null).statusCode(200);
        como(cuenta).when().get(mis).then().body("viajes[1].calificacion", equalTo(5)).body("viajes[1].puedeCalificar", equalTo(false));
        como(cuenta).when().get(mis + "?pagina=1").then().body("viajes", hasSize(0)).body("total", equalTo(2));

        como(Clientes.nuevo("Otra")).when().get(mis).then().body("total", equalTo(0));
        given().when().get(mis).then().statusCode(401);

        // En «Mi historial» dice a dónde fue y no habla de entregas.
        como(cuenta).when().get("/api/clientes/historial").then().statusCode(200)
                .body("pedidos.find { it.id == " + id + " }.resumen", containsString("Taxi de Centro a Barrio de San José"));
    }

    @Test
    void elPromedioSaleDesdeTresYElChoferNoVeQuienOpino() {
        Chofer c = chofer("Chofer Promedio");
        int[] estrellas = {5, 4, 4};
        for (int i = 0; i < estrellas.length; i++) {
            como(c.token()).when().get("/api/chofer/hoy").then().body("calificacion", nullValue());
            String cuenta = Clientes.nuevo("Pasajera " + i);
            califica(cuenta, viaje(cuenta, c, "A_BORDO", "TERMINADO"), estrellas[i], "Comentario " + i).statusCode(200);
        }
        como(c.token()).when().get("/api/chofer/hoy").then().body("calificacion.promedio", equalTo(4.3f)).body("calificacion.total", equalTo(3));
        String cuenta = Clientes.nuevo("Siguiente");
        int id = viaje(cuenta, c);
        como(cuenta).when().get(MIS + "/viajes/" + id).then().body("promedioChofer.promedio", equalTo(4.3f));
        como(c.token()).when().get("/api/chofer/viajes").then().body("enCurso.promedioChofer", nullValue());
        como(cuenta).body(Map.of()).when().post(MIS + "/viajes/" + id + "/cancelar").then().statusCode(200);

        como(dueno).when().get(SITIO + "/calificaciones").then().statusCode(200)
                .body("choferes.find { it.chofer.id == " + c.id() + " }.promedio", equalTo(4.3f))
                .body("recientes.comentario", hasItem("Comentario 2"));
        como(c.token()).when().get(SITIO + "/calificaciones").then().statusCode(403);
    }

    @Test
    void laQuejaTieneFolioRespuestaYLaBaseNoLaVe() {
        Chofer c = chofer("Chofer Con Queja");
        String cuenta = Clientes.nuevo("Quique Queja");
        int id = viaje(cuenta, c, "A_BORDO", "TERMINADO");
        como(cuenta).body(Map.of("tipo", "QUEJA", "asunto", "CLIMA", "texto", "x")).when()
                .post(MIS + "/sitios/sitio-azteca/quejas").then().statusCode(400);
        int queja = como(cuenta).body(Map.of("tipo", "QUEJA", "asunto", "MANEJO", "texto", "Iba muy rápido", "viajeId", id)).when()
                .post(MIS + "/sitios/sitio-azteca/quejas").then().statusCode(201)
                .body("folio", containsString("Q-")).body("nombreChofer", equalTo("Chofer Con Queja")).body("estado", equalTo("NUEVA"))
                .extract().path("id");
        given().contentType(ContentType.JSON).body(Map.of("tipo", "QUEJA", "asunto", "OTRO", "texto", "Sin cuenta")).when()
                .post(MIS + "/sitios/sitio-azteca/quejas").then().statusCode(401);
        como(Clientes.nuevo("Otra")).when().get(MIS + "/quejas").then().body("$", hasSize(0));

        String q = SITIO + "/quejas";
        como(dueno).when().get(q).then().statusCode(200).body("find { it.id == " + queja + " }.pasajero.nombre", equalTo("Quique Queja"));
        como(dueno).body(Map.of("estado", "RESUELTA")).when().put(q + "/" + queja).then().statusCode(400);
        como(dueno).body(Map.of("estado", "RESUELTA", "respuesta", "Hablamos con el chofer.")).when().put(q + "/" + queja).then().statusCode(200);
        como(cuenta).when().get(MIS + "/quejas").then().body("[0].estado", equalTo("RESUELTA"))
                .body("[0].respuesta", equalTo("Hablamos con el chofer.")).body("[0].respondio", nullValue());

        // La base no ve quejas ni calificaciones.
        String base = QuarkusTransaction.requiringNew().call(() -> {
            var u = mx.sierrasurenlinea.plataforma.seguridad.Usuario.<mx.sierrasurenlinea.plataforma.seguridad.Usuario>findById((long) c.id());
            u.rol = Rol.BASE;
            return u.telefono;
        });
        String clave = "clave-de-base-1";
        como(dueno).body(Map.of("nueva", clave)).when().put("/api/admin/usuarios/" + c.id() + "/contrasena").then().statusCode(204);
        String token = given().contentType(ContentType.JSON).body(Map.of("correo", base, "contrasena", clave)).when()
                .post("/api/auth/entrar").then().statusCode(200).extract().path("token");
        como(token).when().get(SITIO).then().statusCode(200);
        como(token).when().get(q).then().statusCode(403);
        como(token).when().get(SITIO + "/calificaciones").then().statusCode(403);

        // Al borrar la cuenta la queja queda sin su nombre ni su texto.
        como(cuenta).body(Map.of("contrasena", "clave-cliente-1")).when().post("/api/clientes/yo/baja").then().statusCode(204);
        como(dueno).when().get(q).then().body("find { it.id == " + queja + " }.pasajero", nullValue())
                .body("texto", not(hasItem("Iba muy rápido"))).body("find { it.id == " + queja + " }.folio", notNullValue());
    }
}
