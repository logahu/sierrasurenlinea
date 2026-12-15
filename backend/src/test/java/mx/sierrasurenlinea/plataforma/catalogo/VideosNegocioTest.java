package mx.sierrasurenlinea.plataforma.catalogo;

import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;

/** El dueño pone desde el panel el video de presentación, su fragmento y los de «Así trabajamos». */
@QuarkusTest
class VideosNegocioTest {

    private static final String SLUG = "belleza";

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> actual(String token) {
        return new HashMap<>(como(token).when().get("/api/admin/negocios/" + SLUG).then().statusCode(200)
                .extract().as(Map.class));
    }

    @Test
    void seGuardanComoIdsYSeMuestranEnElSitio() {
        String dueno = Sesiones.dueno();
        Map<String, Object> antes = actual(dueno);
        try {
            Map<String, Object> m = actual(dueno);
            m.put("videoPresentacion", "https://youtube.com/watch?v=aMSvIW2byac&feature=shared");
            m.put("videoInicio", 21);
            m.put("videoFin", 31);
            m.put("videosProceso", List.of("https://youtube.com/shorts/JLoxk6vEe-0?si=abc"));
            como(dueno).body(m).when().put("/api/admin/negocios/" + SLUG).then().statusCode(200)
                    .body("videoPresentacion", equalTo("aMSvIW2byac"))
                    .body("videosProceso", contains("JLoxk6vEe-0"));
            given().when().get("/api/negocios/" + SLUG).then().statusCode(200)
                    .body("videoPresentacion", equalTo("aMSvIW2byac"))
                    .body("videoInicio", equalTo(21)).body("videoFin", equalTo(31))
                    .body("videosProceso", contains("JLoxk6vEe-0"));

            // Guardar lo mismo que devuelve el panel no cambia nada.
            como(dueno).body(actual(dueno)).when().put("/api/admin/negocios/" + SLUG).then().statusCode(200)
                    .body("videoPresentacion", equalTo("aMSvIW2byac")).body("videoFin", equalTo(31));

            // Otro sitio, fragmento al revés o muy largo: no.
            Map<String, Object> x = new HashMap<>(m);
            x.put("videoPresentacion", "https://vimeo.com/123456789");
            como(dueno).body(x).when().put("/api/admin/negocios/" + SLUG).then().statusCode(400);
            x = new HashMap<>(m);
            x.put("videoInicio", 40);
            como(dueno).body(x).when().put("/api/admin/negocios/" + SLUG).then().statusCode(400);
            x.put("videoInicio", 0);
            x.put("videoFin", 45);
            como(dueno).body(x).when().put("/api/admin/negocios/" + SLUG).then().statusCode(400);

            // Vacíos los quitan.
            m.put("videoPresentacion", "");
            m.put("videoInicio", null);
            m.put("videoFin", null);
            m.put("videosProceso", List.of());
            como(dueno).body(m).when().put("/api/admin/negocios/" + SLUG).then().statusCode(200)
                    .body("videoPresentacion", nullValue()).body("videosProceso", empty());
        } finally {
            Map<String, Object> r = new HashMap<>(antes);
            r.put("videoPresentacion", "");
            r.put("videosProceso", List.of());
            como(dueno).body(r).when().put("/api/admin/negocios/" + SLUG).then().statusCode(200);
        }
    }

    @Test
    void instagramYFacebookSeGuardanLimpiosYSeMuestranEnElSitio() {
        String dueno = Sesiones.dueno();
        Map<String, Object> antes = actual(dueno);
        try {
            Map<String, Object> m = actual(dueno);
            m.put("instagram", "https://www.instagram.com/florgonzalezlash/");
            m.put("facebook", "https://www.facebook.com/florgonzalezlash?mibextid=LQQJ4d");
            m.put("videosInstagram", List.of("https://www.instagram.com/reel/DaQ3rZRPi76/?igsh=x"));
            como(dueno).body(m).when().put("/api/admin/negocios/" + SLUG).then().statusCode(200)
                    .body("instagram", equalTo("florgonzalezlash"))
                    .body("facebook", equalTo("https://www.facebook.com/florgonzalezlash"))
                    .body("videosInstagram", contains("DaQ3rZRPi76"));
            given().when().get("/api/negocios/" + SLUG).then().statusCode(200)
                    .body("instagram", equalTo("florgonzalezlash"))
                    .body("videosInstagram", contains("DaQ3rZRPi76"));

            // Sin los campos (un panel viejo), no cambian; vacíos los quitan.
            Map<String, Object> sin = actual(dueno);
            sin.remove("instagram");
            sin.remove("facebook");
            sin.remove("videosInstagram");
            como(dueno).body(sin).when().put("/api/admin/negocios/" + SLUG).then().statusCode(200)
                    .body("instagram", equalTo("florgonzalezlash"));
            m.put("instagram", "");
            m.put("facebook", "");
            m.put("videosInstagram", List.of());
            como(dueno).body(m).when().put("/api/admin/negocios/" + SLUG).then().statusCode(200)
                    .body("instagram", nullValue()).body("facebook", nullValue()).body("videosInstagram", empty());

            m.put("facebook", "https://otro-sitio.com/florgonzalezlash");
            como(dueno).body(m).when().put("/api/admin/negocios/" + SLUG).then().statusCode(400);
        } finally {
            Map<String, Object> r = new HashMap<>(antes);
            r.put("instagram", "");
            r.put("facebook", "");
            r.put("videosInstagram", List.of());
            como(dueno).body(r).when().put("/api/admin/negocios/" + SLUG).then().statusCode(200);
        }
    }
}
