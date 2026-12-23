package mx.sierrasurenlinea.plataforma.tema;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.comun.Hora;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tema del sitio: calendario de temporadas, modo fijo, paletas y normal, desde el panel. */
@QuarkusTest
class TemaDelSitioTest {

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    private static void hoyEs(int anio, int mes, int dia) {
        Hora.usarReloj(Clock.fixed(ZonedDateTime.of(anio, mes, dia, 12, 0, 0, 0, Hora.ZONA).toInstant(), Hora.ZONA));
    }

    @AfterEach
    void dejarComoEstaba() {
        Hora.usarReloj(null);
        QuarkusTransaction.requiringNew().run(() -> {
            TemaSitio t = TemaSitio.actual();
            t.modo = TemaSitio.AUTOMATICO;
            t.tema = null;
            TemporadaSitio n = TemporadaSitio.porSlug("navidad").orElseThrow();
            n.inicioMes = 12; n.inicioDia = 1; n.finMes = 12; n.finDia = 25; n.activa = true;
            n.saludo = "¡Feliz Navidad! Que tus posadas se llenen de ponche, piñatas y familia.";
        });
    }

    private static Map<String, Object> modo(String modo, String tema) {
        Map<String, Object> m = new HashMap<>();
        m.put("modo", modo);
        m.put("tema", tema);
        return m;
    }

    @Test
    void enAutomaticoSigueElCalendario() {
        hoyEs(2026, 12, 10);
        given().when().get("/api/sitio/tema").then().statusCode(200)
                .body("modo", equalTo("AUTOMATICO")).body("temporada.slug", equalTo("navidad"))
                .body("temporada.saludo", equalTo("¡Feliz Navidad! Que tus posadas se llenen de ponche, piñatas y familia."))
                .body("paleta", nullValue());
        hoyEs(2027, 1, 4);
        given().when().get("/api/sitio/tema").then().body("temporada.slug", equalTo("reyes"));
        hoyEs(2027, 3, 15);
        given().when().get("/api/sitio/tema").then().body("temporada", nullValue());
    }

    @Test
    void elDuenoCambiaElModo() {
        hoyEs(2027, 3, 15);
        String dueno = Sesiones.dueno();
        como(dueno).when().get("/api/admin/tema").then().statusCode(200)
                .body("modo", equalTo("AUTOMATICO")).body("temporadas.slug", hasItem("reyes"))
                .body("paletas.slug", hasItem("anil"));

        como(dueno).body(modo("FIJO", "navidad")).when().put("/api/admin/tema").then().statusCode(200)
                .body("hoy.temporada.slug", equalTo("navidad"));
        given().when().get("/api/sitio/tema").then().body("temporada.slug", equalTo("navidad"));

        como(dueno).body(modo("PALETA", "anil")).when().put("/api/admin/tema").then().statusCode(200);
        given().when().get("/api/sitio/tema").then().body("paleta", equalTo("anil")).body("temporada", nullValue());

        como(dueno).body(modo("NORMAL", "anil")).when().put("/api/admin/tema").then().statusCode(200).body("tema", nullValue());
        given().when().get("/api/sitio/tema").then().body("paleta", nullValue()).body("temporada", nullValue());

        // Solo temas que el sitio sabe pintar.
        como(dueno).body(modo("PALETA", "neon")).when().put("/api/admin/tema").then().statusCode(400);
        como(dueno).body(modo("FIJO", "halloween")).when().put("/api/admin/tema").then().statusCode(400);
        como(dueno).body(modo("FIESTA", null)).when().put("/api/admin/tema").then().statusCode(400);
    }

    @Test
    void elDuenoMueveLasFechasYApagaUnaTemporada() {
        String dueno = Sesiones.dueno();
        Map<String, Object> f = new HashMap<>();
        f.put("inicioMes", 12); f.put("inicioDia", 12); f.put("finMes", 1); f.put("finDia", 1);
        f.put("saludo", "  Felices   fiestas  "); f.put("activa", true);
        como(dueno).body(f).when().put("/api/admin/tema/temporadas/navidad").then().statusCode(200)
                .body("inicioDia", equalTo(12)).body("finMes", equalTo(1)).body("saludo", equalTo("Felices fiestas"));
        hoyEs(2026, 12, 31);
        given().when().get("/api/sitio/tema").then().body("temporada.slug", equalTo("navidad"))
                .body("temporada.saludo", equalTo("Felices fiestas"));

        f.put("activa", false);
        como(dueno).body(f).when().put("/api/admin/tema/temporadas/navidad").then().statusCode(200);
        given().when().get("/api/sitio/tema").then().body("temporada", nullValue());

        f.put("finMes", 2); f.put("finDia", 30);
        como(dueno).body(f).when().put("/api/admin/tema/temporadas/navidad").then().statusCode(400);
        como(dueno).body(f).when().put("/api/admin/tema/temporadas/halloween").then().statusCode(404);
    }

    @Test
    void sinSesionNoSeEntraAlPanel() {
        given().contentType(ContentType.JSON).when().get("/api/admin/tema").then().statusCode(401);
        given().contentType(ContentType.JSON).body(modo("NORMAL", null)).when().put("/api/admin/tema").then().statusCode(401);
    }

    @Test
    void rangoQueCruzaElAnio() {
        assertTrue(TemporadaSitio.incluye(12, 26, 1, 6, LocalDate.of(2026, 12, 31)));
        assertTrue(TemporadaSitio.incluye(12, 26, 1, 6, LocalDate.of(2027, 1, 6)));
        assertFalse(TemporadaSitio.incluye(12, 26, 1, 6, LocalDate.of(2027, 1, 7)));
        assertFalse(TemporadaSitio.incluye(12, 1, 12, 25, LocalDate.of(2026, 12, 26)));
    }
}
