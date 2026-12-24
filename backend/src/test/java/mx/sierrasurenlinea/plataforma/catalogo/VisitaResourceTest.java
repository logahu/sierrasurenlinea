package mx.sierrasurenlinea.plataforma.catalogo;

import io.quarkus.test.junit.QuarkusTest;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;

@QuarkusTest
class VisitaResourceTest {

    private static long visitar(String ruta, Boolean contar) {
        String cuerpo = contar == null
                ? "{\"ruta\":\"" + ruta + "\"}"
                : "{\"ruta\":\"" + ruta + "\",\"contar\":" + contar + "}";
        return given().contentType(ContentType.JSON).body(cuerpo)
                .when().post("/api/visitas")
                .then().statusCode(200)
                .body("ruta", equalTo(ruta))
                .extract().jsonPath().getLong("total");
    }

    @Test
    void laPrimeraVisitaCreaElContadorYLasSiguientesSuman() {
        assertEquals(1, visitar("/belleza/producto/16", null));
        assertEquals(2, visitar("/belleza/producto/16", true));
        assertEquals(3, visitar("/belleza/producto/16", null));
    }

    @Test
    void conContarFalseSoloConsulta() {
        long antes = visitar("/vinateria", true);
        assertEquals(antes, visitar("/vinateria", false));
    }

    @Test
    void unaPaginaSinVisitasDevuelveCero() {
        assertEquals(0, visitar("/inflables/producto/99", false));
    }

    @Test
    void cadaPaginaLlevaSuPropioContador() {
        visitar("/turamohoy", true);
        long portada = visitar("/", true);
        assertEquals(portada, visitar("/", false));
        given().when().get("/api/visitas").then().statusCode(401);
        given().auth().oauth2(Sesiones.dueno()).when().get("/api/visitas")
                .then().statusCode(200)
                .body("ruta", hasItem("/turamohoy"))
                .body("ruta", hasItem("/"));
    }

    @Test
    void cuentaLosEscaneosDeCadaCodigoQr() {
        visitar("/qr/belleza/agendar", true);
        visitar("/qr/belleza/agendar", true);
        visitar("/qr/belleza/resena", true);
        visitar("/qr/belleza/resena", false);
        given().auth().oauth2(Sesiones.dueno()).when().get("/api/admin/qr/belleza").then().statusCode(200)
                .body("agendar.hoy", equalTo(2)).body("agendar.ultimos30", equalTo(2)).body("agendar.total", equalTo(2))
                .body("resena.total", equalTo(1));
        given().when().get("/api/admin/qr/belleza").then().statusCode(401);
        // En el tablero no son páginas vistas.
        given().auth().oauth2(Sesiones.dueno()).when().get("/api/admin/tablero?dias=7").then().statusCode(200)
                .body("paginas.ruta", org.hamcrest.Matchers.not(hasItem("/qr/belleza/agendar")));
    }

    @Test
    void rechazaRutasQueNoSonDelSitio() {
        for (String mala : new String[]{"", "turamohoy", "/../etc", "/TuRamo", "/a/b", "/x?y=1",
                "/" + "a".repeat(61), "/turamohoy/producto/abc", "/qr/belleza", "/qr/belleza/otro"}) {
            given().contentType(ContentType.JSON).body("{\"ruta\":\"" + mala + "\"}")
                    .when().post("/api/visitas")
                    .then().statusCode(400);
        }
        given().contentType(ContentType.JSON).body("{}")
                .when().post("/api/visitas")
                .then().statusCode(400);
    }

    private static void assertEquals(long esperado, long real) {
        org.junit.jupiter.api.Assertions.assertEquals(esperado, real);
    }
}
