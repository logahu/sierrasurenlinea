package mx.sierrasurenlinea.plataforma.catalogo;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import mx.sierrasurenlinea.plataforma.catalogo.model.VisitaDia;
import mx.sierrasurenlinea.plataforma.catalogo.model.VisitanteDia;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Visitantes por día y origen. Cada prueba usa un número de días distinto para no mezclarse. */
@QuarkusTest
class VisitantesTest {

    private static final String CHROME = "Mozilla/5.0 (Linux; Android 14) Chrome/130.0 Mobile Safari/537.36";

    private static long total(String ambito, int dias, String origen) {
        return QuarkusTransaction.requiringNew().call(() -> VisitanteDia.<VisitanteDia>find(
                        "ambito = ?1 and dia = ?2 and diasDesde = ?3 and origen = ?4", ambito, VisitaDia.hoy(), dias, origen)
                .firstResultOptional().map(v -> v.total).orElse(0L));
    }

    private static long renglonesDe(String ambito) {
        return QuarkusTransaction.requiringNew().call(() -> VisitanteDia.count("ambito", ambito));
    }

    private static long visitar(String navegador, String ruta, boolean contar, Object... visitantes) {
        return given().contentType(ContentType.JSON).header("User-Agent", navegador)
                .body(Map.of("ruta", ruta, "contar", contar, "visitantes", List.of(visitantes)))
                .when().post("/api/visitas").then().statusCode(200).extract().jsonPath().getLong("total");
    }

    private static Map<String, Object> v(String ambito, int dias, String origen) {
        return Map.of("ambito", ambito, "diasDesde", dias, "origen", origen);
    }

    @Test
    void cuentaAlVisitanteEnElSitioYEnElNegocio() {
        visitar(CHROME, "/belleza", true, v("/", 11, "facebook"), v("belleza", 12, "facebook"));
        visitar(CHROME, "/belleza/producto/16", false, v("belleza", 12, "facebook"));
        assertEquals(1, total("/", 11, "facebook"));
        assertEquals(2, total("belleza", 12, "facebook"));
    }

    @Test
    void cuentaAunqueLaPaginaYaSeHayaContadoEnLaSesion() {
        visitar(CHROME, "/vinateria", false, v("vinateria", 13, "directo"));
        assertEquals(1, total("vinateria", 13, "directo"));
    }

    @Test
    void ignoraLoQueNoEsValidoPeroCuentaLaPagina() {
        long antes = visitar(CHROME, "/turamohoy", false);
        long despues = visitar(CHROME, "/turamohoy", true,
                v("turamohoy", 0, "qr"), v("turamohoy", 91, "qr"), v("turamohoy", 14, "inventado"),
                v("belleza", 14, "qr"));
        assertEquals(antes + 1, despues);
        assertEquals(0, total("turamohoy", 0, "qr"));
        assertEquals(0, total("turamohoy", 91, "qr"));
        assertEquals(0, total("turamohoy", 14, "inventado"));
        assertEquals(0, total("belleza", 14, "qr"), "solo cuenta el negocio de la ruta");
    }

    @Test
    void noCreaRenglonesDePaginasQueNoSonNegocios() {
        visitar(CHROME, "/ayuda", true, v("ayuda", 15, "google"), v("/", 15, "google"));
        assertEquals(0, renglonesDe("ayuda"));
        assertEquals(1, total("/", 15, "google"));
    }

    @Test
    void losRobotsNoCuentan() {
        long antes = visitar(CHROME, "/inflables", false);
        for (String robot : List.of("Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)",
                "facebookexternalhit/1.1")) {
            assertEquals(antes, visitar(robot, "/inflables", true, v("/", 16, "google")));
        }
        assertEquals(0, total("/", 16, "google"));
    }
}
