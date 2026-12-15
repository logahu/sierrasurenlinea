package mx.sierrasurenlinea.plataforma.catalogo;

import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;

/** Carrusel de fotos en la página del negocio: se arma en el panel › Fotos. */
@QuarkusTest
class GaleriaNegocioTest {

    private static final String SLUG = "belleza";
    private static final String RUTA = "/api/admin/negocios/" + SLUG + "/galeria";

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> actual(String token) {
        return new HashMap<>(como(token).when().get("/api/admin/negocios/" + SLUG).then().statusCode(200)
                .extract().as(Map.class));
    }

    private static String subir(String token) {
        return como(token).body(Map.of("tipo", "image/webp", "bytes", 90_000))
                .when().post("/api/admin/negocios/" + SLUG + "/fotos").then().statusCode(200).extract().path("url");
    }

    @Test
    void seGuardaEnOrdenSeMuestraEnElSitioYCuentaComoUso() {
        String dueno = Sesiones.dueno();
        String foto1 = subir(dueno);
        String foto2 = subir(dueno);
        try {
            como(dueno).body(Map.of("fotos", List.of(foto2, foto1, foto2))).when().put(RUTA).then().statusCode(200)
                    .body("galeria", contains(foto2, foto1));
            given().when().get("/api/negocios/" + SLUG).then().statusCode(200)
                    .body("galeria", contains(foto2, foto1));
            // En «Fotos» aparece en uso, para que no se borre y deje el carrusel sin imagen.
            como(dueno).when().get("/api/admin/negocios/" + SLUG + "/fotos").then().statusCode(200)
                    .body("fotos.find { it.url == '" + foto1 + "' }.usos", hasItem("Carrusel del negocio"));

            // Guardar los demás datos del negocio no lo toca.
            como(dueno).body(actual(dueno)).when().put("/api/admin/negocios/" + SLUG).then().statusCode(200)
                    .body("galeria", contains(foto2, foto1));

            // Fotos de otro negocio no entran; más de 12 tampoco.
            como(dueno).body(Map.of("fotos", List.of(foto1.replace("/" + SLUG + "/", "/turamohoy/"))))
                    .when().put(RUTA).then().statusCode(400);
            como(dueno).body(Map.of("fotos", Collections.nCopies(13, foto1))).when().put(RUTA).then().statusCode(400);
        } finally {
            como(dueno).body(Map.of("fotos", List.of())).when().put(RUTA).then().statusCode(200)
                    .body("galeria", empty());
            given().when().get("/api/negocios/" + SLUG).then().statusCode(200).body("galeria.size()", equalTo(0));
        }
    }
}
