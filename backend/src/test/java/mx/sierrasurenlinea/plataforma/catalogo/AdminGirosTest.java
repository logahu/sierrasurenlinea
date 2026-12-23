package mx.sierrasurenlinea.plataforma.catalogo;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.catalogo.model.Giro;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;

/** Giros desde el panel: agregar, editar, ordenar y eliminar (solo sin negocios). */
@QuarkusTest
class AdminGirosTest {

    private List<String> ordenOriginal;

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    @BeforeEach
    void recordarOrden() {
        ordenOriginal = QuarkusTransaction.requiringNew().call(() -> Giro.enOrden().stream().map(g -> g.slug).toList());
    }

    @AfterEach
    void dejarComoEstaba() {
        QuarkusTransaction.requiringNew().run(() -> {
            Giro.delete("slug not in ?1", ordenOriginal);
            for (Giro g : Giro.<Giro>listAll()) {
                g.orden = ordenOriginal.indexOf(g.slug) + 1;
            }
        });
    }

    private static Map<String, Object> datos(String nombre, String icono) {
        Map<String, Object> m = new HashMap<>();
        m.put("nombre", nombre);
        m.put("icono", icono);
        return m;
    }

    @Test
    void elAdministradorManejaLosGiros() {
        String dueno = Sesiones.dueno();
        como(dueno).when().get("/api/admin/giros").then().statusCode(200)
                .body("iconos", hasItem("escuela")).body("iconos", hasItem("salud"))
                .body("giros.find { it.slug == 'flores' }.nombres", hasItem("TuRamoHoy"));

        // Alta: la dirección se arma con el nombre y va al final.
        como(dueno).body(datos("  Mascotas   y veterinarias ", "caja")).when().post("/api/admin/giros").then().statusCode(201)
                .body("slug", equalTo("mascotas-y-veterinarias")).body("nombre", equalTo("Mascotas y veterinarias"))
                .body("orden", equalTo(ordenOriginal.size() + 1)).body("negocios", equalTo(0));
        como(dueno).body(datos("Mascotas y veterinarias", "caja")).when().post("/api/admin/giros").then().statusCode(409);
        como(dueno).body(datos("Ópticas", "unicornio")).when().post("/api/admin/giros").then().statusCode(400);
        Map<String, Object> conSlug = datos("Papelerías", "clases");
        conSlug.put("slug", "Papeleria Mala");
        como(dueno).body(conSlug).when().post("/api/admin/giros").then().statusCode(400);
        given().when().get("/api/giros").then().body("slug", hasItem("mascotas-y-veterinarias"));

        // Editar: nombre e ícono, no la dirección.
        como(dueno).body(datos("Mascotas", "flor")).when().put("/api/admin/giros/mascotas-y-veterinarias").then().statusCode(200)
                .body("slug", equalTo("mascotas-y-veterinarias")).body("nombre", equalTo("Mascotas")).body("icono", equalTo("flor"));
        como(dueno).body(datos("Belleza", "flor")).when().put("/api/admin/giros/mascotas-y-veterinarias").then().statusCode(409);

        // Orden: todos los giros, una vez cada uno.
        List<String> nuevo = new ArrayList<>(ordenOriginal);
        nuevo.add(0, "mascotas-y-veterinarias");
        como(dueno).body(Map.of("slugs", nuevo)).when().put("/api/admin/giros/orden").then().statusCode(200)
                .body("giros[0].slug", equalTo("mascotas-y-veterinarias"));
        given().when().get("/api/giros").then().body("[0].slug", equalTo("mascotas-y-veterinarias"));
        como(dueno).body(Map.of("slugs", List.of("flores"))).when().put("/api/admin/giros/orden").then().statusCode(400);

        // Eliminar: con negocios no; vacío sí.
        como(dueno).when().delete("/api/admin/giros/flores").then().statusCode(409)
                .body("mensaje", containsString("TuRamoHoy"));
        como(dueno).when().delete("/api/admin/giros/mascotas-y-veterinarias").then().statusCode(204);
        given().when().get("/api/giros").then().body("slug", not(hasItem("mascotas-y-veterinarias")));
        como(dueno).when().delete("/api/admin/giros/mascotas-y-veterinarias").then().statusCode(404);
    }

    @Test
    void soloElAdministrador() {
        given().when().get("/api/admin/giros").then().statusCode(401);
        como(mx.sierrasurenlinea.plataforma.clientes.Clientes.nuevo("Cliente curioso")).when().get("/api/admin/giros").then().statusCode(403);
    }
}
