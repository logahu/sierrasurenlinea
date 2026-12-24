package mx.sierrasurenlinea.modulos.agenda;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** La agenda en la TV: un enlace de solo lectura, sin datos del cliente, que se puede cancelar. */
@QuarkusTest
class AgendaEnTvTest {

    private static final String SLUG = "estudio-melgarejo";
    private static final String EQUIPO = "/api/admin/negocios/" + SLUG + "/equipo";
    private static final String PANTALLAS = "/api/admin/pantallas/" + SLUG + "/agenda";
    /** Un lunes que no usan las otras pruebas de agenda (comparten la base). */
    private static final String DIA = "2027-02-15";

    private String dueno;
    private String telAna;
    private int ana;

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    @BeforeEach
    void preparar() {
        RelojAgenda.fijar(LocalDateTime.of(2027, 2, 15, 9, 30));
        dueno = Sesiones.dueno();
        telAna = Clientes.telefonoNuevo();
        ana = como(dueno).body(Map.of("nombre", "Ana En Tele", "telefono", telAna, "contrasena", "clave-empleado-1"))
                .when().post(EQUIPO).then().statusCode(201).extract().path("id");
    }

    @AfterEach
    void limpiar() {
        List<Integer> ids = como(dueno).when().get(PANTALLAS).then().statusCode(200).extract().path("id");
        ids.forEach(id -> como(dueno).when().delete(PANTALLAS + "/" + id).then().statusCode(204));
        RelojAgenda.real();
        como(dueno).body(Map.of("nombre", "x", "activo", false)).when().put(EQUIPO + "/" + ana).then().statusCode(200);
    }

    private String crear(String nombre) {
        String url = como(dueno).body(Map.of("nombre", nombre)).when().post(PANTALLAS).then().statusCode(201)
                .body("url", containsString("/tv/agenda/")).extract().path("url");
        return "/api/pantalla/agenda/" + url.substring(url.lastIndexOf('/') + 1);
    }

    @Test
    void muestraLasCitasDeHoySinDatosDelCliente() {
        List<Integer> servicios = como(dueno).when().get("/api/admin/nueva-cita/" + SLUG + "/servicios").then()
                .extract().jsonPath().getList("id");
        String tel = Clientes.telefonoNuevo();
        como(dueno).body(Map.of("servicios", servicios.subList(0, 1), "fecha", DIA, "hora", "10:00", "empleadoId", ana,
                        "nombre", "Josefina Reyes López", "telefono", tel, "notas", "Es alérgica"))
                .when().post("/api/admin/nueva-cita/" + SLUG).then().statusCode(201);

        String cuerpo = given().when().get(crear("TV de recepción")).then().statusCode(200)
                .body("negocio", equalTo("Estudio Melgarejo")).body("ahora", startsWith("2027-02-15T09:30"))
                .body("horario", hasSize(2))
                .body("personas.find { it.nombre == 'Ana En Tele' }.citas.cliente", contains("Josefina R."))
                .body("personas.find { it.nombre == 'Ana En Tele' }.citas[0].inicio", startsWith("2027-02-15T10:00"))
                .body("personas.find { it.nombre == 'Ana En Tele' }.citas[0].confirmada", equalTo(true))
                .body("personas.find { it.nombre == 'Ana En Tele' }.citas[0].atendida", equalTo(false))
                .extract().asString();
        assertFalse(cuerpo.contains(tel) || cuerpo.contains("Reyes") || cuerpo.contains("alérgica"), cuerpo);
    }

    @Test
    void alCancelarlaDejaDeMostrarse() {
        String tv = crear("TV que se va");
        int id = como(dueno).when().get(PANTALLAS).then().body("nombre", contains("TV que se va"))
                .body("[0]", not(org.hamcrest.Matchers.hasKey("url"))).extract().path("[0].id");
        given().when().get(tv).then().statusCode(200);
        como(dueno).when().delete(PANTALLAS + "/" + id).then().statusCode(204);
        given().when().get(tv).then().statusCode(410).body("mensaje", containsString("ya no está activa"));
        como(dueno).when().delete(PANTALLAS + "/" + id).then().statusCode(404);
    }

    @Test
    void elEnlaceDeLaAgendaNoAbreLaBaseNiSeAdivina() {
        String tv = crear("TV de recepción");
        given().when().get(tv.replace("/agenda/", "/taxis/")).then().statusCode(410);
        given().when().get("/api/pantalla/agenda/" + "x".repeat(43)).then().statusCode(410);
        given().when().get("/api/pantalla/agenda/corto").then().statusCode(410);
    }

    @Test
    void soloLaCreanElAdministradorYElEncargadoYHastaCinco() {
        como(Sesiones.entrar(telAna, "clave-empleado-1")).body(Map.of("nombre", "TV")).when().post(PANTALLAS).then().statusCode(403);
        given().contentType(ContentType.JSON).when().get(PANTALLAS).then().statusCode(401);
        como(dueno).body(Map.of("nombre", " ")).when().post(PANTALLAS).then().statusCode(400);
        como(dueno).body(Map.of("nombre", "TV")).when().post(PANTALLAS.replace("/agenda", "/taxis")).then().statusCode(409);
        for (int i = 1; i <= 5; i++) {
            crear("TV " + i);
        }
        como(dueno).body(Map.of("nombre", "TV 6")).when().post(PANTALLAS).then().statusCode(409);
    }
}
