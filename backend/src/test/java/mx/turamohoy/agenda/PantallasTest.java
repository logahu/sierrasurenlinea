package mx.turamohoy.agenda;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;
import mx.turamohoy.admin.Sesiones;
import mx.turamohoy.clientes.Clientes;
import mx.turamohoy.recepcion.CitasRecepcion;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Pantallas de agenda (TV): enlace de solo lectura, sin datos privados y revocable. */
@QuarkusTest
class PantallasTest {

    private static final String SLUG = "estudio-melgarejo";
    private static final String PANTALLAS = "/api/admin/agenda/negocios/" + SLUG + "/pantallas";
    private static final String EQUIPO = "/api/admin/negocios/" + SLUG + "/equipo";
    // Viernes, lejos de las fechas de las otras pruebas de agenda.
    private static final String DIA = "2026-11-27";

    @Inject
    CitasRecepcion citas;

    private Integer elena;

    private static RequestSpecification dueno() {
        return given().auth().oauth2(Sesiones.dueno()).contentType(ContentType.JSON);
    }

    @BeforeEach
    void lunes() {
        Agenda.reloj = Clock.fixed(LocalDateTime.of(2026, 11, 16, 9, 30).atZone(Agenda.ZONA).toInstant(), Agenda.ZONA);
    }

    @AfterEach
    void limpiar() {
        Agenda.reloj = Clock.system(Agenda.ZONA);
        if (elena != null) {
            dueno().body(Map.of("nombre", "x", "activo", false)).when().put(EQUIPO + "/" + elena).then().statusCode(200);
        }
    }

    private static String token(String url) {
        return url.substring(url.lastIndexOf('/') + 1);
    }

    @Test
    void laTvVeLaAgendaSinDatosPrivadosHastaQueSeDesactiva() {
        elena = dueno().body(Map.of("nombre", "Elena Pantalla", "telefono", Clientes.telefonoNuevo(), "contrasena", "clave-empleado-1"))
                .when().post(EQUIPO).then().statusCode(201).extract().path("id");
        Long servicio = citas.servicios(SLUG).get(0).id();
        citas.reservar(new CitasRecepcion.Solicitud(SLUG, Clientes.telefonoNuevo(), "Josefina Reyes López", List.of(servicio),
                DIA, "12:00", elena.longValue(), "Alergia al tinte", true));

        String url = dueno().body(Map.of("nombre", "TV de recepción")).when().post(PANTALLAS).then().statusCode(201)
                .body("url", startsWith("https://sitio.prueba/pantalla/")).extract().path("url");
        String token = token(url);
        Integer id = dueno().when().get(PANTALLAS).then().statusCode(200)
                .body("nombre", hasItem("TV de recepción")).extract().path("find { it.nombre == 'TV de recepción' }.id");

        // Sin sesión, solo con el token: la agenda del día, sin teléfono, notas, folio ni apellido.
        given().queryParam("desde", DIA).when().get("/api/pantalla/" + token).then().statusCode(200)
                .body("negocioNombre", equalTo("Estudio Melgarejo"))
                .body("profesionales.nombre", hasItem("Elena Pantalla"))
                .body("citas.find { it.empleadoNombre == 'Elena Pantalla' }.clienteNombre", equalTo("Josefina R."))
                .body("citas.find { it.empleadoNombre == 'Elena Pantalla' }.clienteTelefono", nullValue())
                .body("citas.find { it.empleadoNombre == 'Elena Pantalla' }.notas", nullValue())
                .body("citas.find { it.empleadoNombre == 'Elena Pantalla' }.folio", nullValue())
                .body("citas.clienteNombre", not(hasItem("Josefina Reyes López")));
        given().queryParam("desde", DIA).queryParam("dias", 7).when().get("/api/pantalla/" + token).then().statusCode(200);
        // Solo de una semana atrás a dos meses adelante.
        given().queryParam("desde", "2027-06-01").when().get("/api/pantalla/" + token).then().statusCode(400);
        given().when().get("/api/pantalla/" + "x".repeat(43)).then().statusCode(410);

        // Desactivada, el enlace deja de servir.
        dueno().when().delete(PANTALLAS + "/" + id).then().statusCode(204);
        given().when().get("/api/pantalla/" + token).then().statusCode(410);
        dueno().when().delete(PANTALLAS + "/" + id).then().statusCode(404);
    }

    @Test
    void soloElNegocioLasAdministraYHayUnMaximo() {
        given().contentType(ContentType.JSON).body(Map.of("nombre", "TV")).when().post(PANTALLAS).then().statusCode(401);
        dueno().body(Map.of("nombre", " ")).when().post(PANTALLAS).then().statusCode(400);

        List<Integer> ids = new java.util.ArrayList<>();
        int activas = dueno().when().get(PANTALLAS).then().extract().path("size()");
        for (int i = activas; i < PantallasResource.MAXIMO_ACTIVAS; i++) {
            ids.add(dueno().body(Map.of("nombre", "TV " + i)).when().post(PANTALLAS).then().statusCode(201).extract().path("id"));
        }
        dueno().body(Map.of("nombre", "Una de más")).when().post(PANTALLAS).then().statusCode(409);
        ids.forEach(i -> dueno().when().delete(PANTALLAS + "/" + i).then().statusCode(204));
    }

    @Test
    void nombreCortoParaLaTv() {
        assertEquals("Josefina R.", PantallasResource.nombreCorto("Josefina Reyes López"));
        assertEquals("Ana", PantallasResource.nombreCorto(" Ana "));
        assertEquals("Cliente", PantallasResource.nombreCorto(null));
    }
}
