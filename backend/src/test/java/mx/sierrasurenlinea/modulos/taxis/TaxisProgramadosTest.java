package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

/** Viajes programados: reglas de la hora, reserva de chofer, activación 20 min antes y cancelación. */
@QuarkusTest
class TaxisProgramadosTest {

    @jakarta.inject.Inject
    Viajes viajes;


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

    /** Mañana a esa hora (Miahuatlán). */
    private static Instant manana(int hora, int minuto) {
        return ZonedDateTime.now(mx.sierrasurenlinea.modulos.agenda.Agenda.ZONA).plusDays(1).withHour(hora).withMinute(minuto)
                .withSecond(0).withNano(0).toInstant();
    }

    private static Map<String, Object> programado(Instant cuando) {
        Map<String, Object> s = solicitud();
        s.put("programadoPara", cuando.toString());
        return s;
    }

    @Test
    void seProgramaSeReservaYSeActivaASuHora() {
        String dueno = Sesiones.dueno();
        String telBase = Clientes.telefonoNuevo();
        como(dueno).body(Map.of("nombre", "Base programados", "telefono", telBase, "contrasena", "clave-segura-9",
                "negocioSlug", "sitio-azteca", "rol", "BASE")).when().post("/api/admin/usuarios").then().statusCode(201);
        String base = entrar(telBase, "clave-segura-9");
        Chofer mario = choferEnServicio(base, "Mario Programado");
        int nora = como(base).body(Map.of("nombre", "Nora Programada", "telefono", Clientes.telefonoNuevo())).when()
                .post(SITIO + "/choferes").then().statusCode(201).extract().path("chofer.id");
        String pasajero = probador(dueno, "Pilar Programa");

        // La hora: de 30 min a 7 días, dentro del turno (6:00 a 22:00).
        como(pasajero).body(programado(Instant.now().plusSeconds(600))).when().post(PEDIR).then().statusCode(400);
        como(pasajero).body(programado(manana(23, 0))).when().post(PEDIR).then().statusCode(400);
        como(pasajero).body(programado(Instant.now().plus(java.time.Duration.ofDays(8)))).when().post(PEDIR).then().statusCode(400);

        Instant diez = manana(10, 0);
        int id = como(pasajero).body(programado(diez)).when().post(PEDIR).then().statusCode(201)
                .body("estado", equalTo("PROGRAMADO")).body("programadoPara", notNullValue()).extract().path("id");
        // No cuenta como viaje en curso ni aparece a los choferes todavía.
        como(pasajero).when().get(VIAJES + "activo").then().statusCode(204);
        como(pasajero).when().get(VIAJES + "programados").then().statusCode(200).body("id", hasItem(id));
        como(mario.token()).when().get("/api/chofer/viajes").then().statusCode(200).body("disponibles.id", not(hasItem(id)));
        como(pasajero).body(Map.of("texto", "Llevo dos maletas")).when().post(VIAJES + id + "/mensajes").then().statusCode(200);

        // La base le reserva a Mario; Mario no puede tener otro a menos de 45 min.
        como(base).when().get(SITIO + "/viajes").then().statusCode(200).body("programados.id", hasItem(id));
        como(base).body(Map.of("choferId", mario.id())).when().put(SITIO + "/viajes/" + id + "/reserva").then().statusCode(200)
                .body("programados.find { it.id == " + id + " }.chofer.nombre", equalTo("Mario Programado"));
        int otro = como(pasajero).body(programado(manana(10, 20))).when().post(PEDIR).then().statusCode(201).extract().path("id");
        como(base).body(Map.of("choferId", mario.id())).when().put(SITIO + "/viajes/" + otro + "/reserva").then().statusCode(409);
        como(base).body(Map.of("choferId", nora)).when().put(SITIO + "/viajes/" + otro + "/reserva").then().statusCode(200);
        como(mario.token()).when().get("/api/chofer/viajes").then().body("programados.id", hasItem(id));

        // 19 minutos antes se activa: Mario está en servicio y libre, queda asignado.
        viajes.procesarProgramados(diez.minusSeconds(19 * 60));
        como(pasajero).when().get(VIAJES + id).then().statusCode(200)
                .body("estado", equalTo("ASIGNADO")).body("chofer.nombre", equalTo("Mario Programado"));
        // Nora no está en servicio: su viaje queda libre para otro chofer.
        viajes.procesarProgramados(manana(10, 20).minusSeconds(19 * 60));
        como(pasajero).when().get(VIAJES + otro).then().statusCode(200)
                .body("estado", equalTo("SOLICITADO")).body("chofer", nullValue());

        // Un tercero se cancela con tiempo: sin marca de cancelación tardía. Ya no se pueden más de 3 pendientes.
        int tercero = como(pasajero).body(programado(manana(12, 0))).when().post(PEDIR).then().statusCode(201).extract().path("id");
        como(pasajero).body(programado(manana(13, 0))).when().post(PEDIR).then().statusCode(201);
        como(pasajero).body(programado(manana(14, 0))).when().post(PEDIR).then().statusCode(201);
        como(pasajero).body(programado(manana(15, 0))).when().post(PEDIR).then().statusCode(409);
        como(pasajero).body(Map.of("motivo", "Cambié de planes")).when().post(VIAJES + tercero + "/cancelar").then().statusCode(200)
                .body("estado", equalTo("CANCELADO")).body("cancelacionTardia", equalTo(false));

        // Limpieza: la base cancela lo que queda.
        for (String grupo : List.of("activos", "programados")) {
            for (Object v : como(base).when().get(SITIO + "/viajes").then().extract().<List<Object>>path(
                    grupo + ".findAll { it.pasajero.nombre == 'Pilar Programa' }.id")) {
                como(base).body(Map.of("motivo", "Fin de la prueba")).when().post(SITIO + "/viajes/" + v + "/cancelar");
            }
        }
        List<String> acciones = como(dueno).when().get("/api/admin/historial?entidad=VIAJE").then().statusCode(200)
                .extract().path("renglones.accion");
        org.hamcrest.MatcherAssert.assertThat(acciones, hasItem(containsString("Programó el viaje")));
        org.hamcrest.MatcherAssert.assertThat(acciones, hasItem(containsString("(reservado)")));
        org.hamcrest.MatcherAssert.assertThat(acciones, hasItem(containsString("no estaba disponible")));
    }
}
