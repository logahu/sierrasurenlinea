package mx.sierrasurenlinea.plataforma.catalogo;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.catalogo.model.ModoPedido;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** «¿Cómo lo contactan sus clientes?»: tipo y modo de pedido en una sola elección, al dar de alta y después. */
@QuarkusTest
class FormaDeAtencionTest {

    private final List<String> creados = new ArrayList<>();

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    private String crear(String token, String nombre, String forma) {
        Map<String, Object> m = new HashMap<>(Map.of("nombre", nombre, "giro", "educacion", "whatsapp", "9511234567"));
        if (forma != null) {
            m.put("forma", forma);
        }
        String slug = como(token).body(m).when().post("/api/admin/negocios").then().statusCode(201).extract().path("slug");
        creados.add(slug);
        return slug;
    }

    @AfterEach
    void borrarLosCreados() {
        QuarkusTransaction.requiringNew().run(() -> {
            var em = Negocio.getEntityManager();
            for (String slug : creados) {
                Negocio.porSlug(slug).ifPresent(n -> {
                    for (String sql : List.of("delete from bitacora where negocio_id = ?1", "delete from negocio_modulo where negocio_id = ?1",
                            "delete from agenda_config where negocio_id = ?1", "delete from negocio where id = ?1")) {
                        em.createNativeQuery(sql).setParameter(1, n.id).executeUpdate();
                    }
                });
            }
        });
        creados.clear();
    }

    @Test
    void soloInformesNoTieneCarrito() {
        assertFalse(ModoPedido.conCarrito(ModoPedido.INFORMES));
        assertFalse(ModoPedido.conCarrito(ModoPedido.COTIZA));
        assertTrue(ModoPedido.conCarrito(ModoPedido.CITA));
    }

    @Test
    void seEligeAlDarDeAltaYSeCambiaDespues() {
        String dueno = Sesiones.dueno();
        String base = "/api/admin/negocios/";
        String escuela = crear(dueno, "Colegio forma de atención", "INFORMES");
        como(dueno).when().get(base + escuela).then().statusCode(200)
                .body("forma", equalTo("INFORMES")).body("modoPedido", equalTo("INFORMES")).body("tipo", equalTo("VENTA"));

        // Sin forma, como antes: vende productos.
        String tienda = crear(dueno, "Tienda forma de atención", null);
        como(dueno).when().get(base + tienda).then().body("forma", equalTo("COMPRA"));

        como(dueno).body(Map.of("forma", "CITA")).when().put(base + escuela + "/forma").then().statusCode(200)
                .body("forma", equalTo("CITA")).body("modoPedido", equalTo("CITA"));
        como(dueno).body(Map.of("forma", "RENTA")).when().put(base + escuela + "/forma").then().statusCode(200)
                .body("forma", equalTo("RENTA")).body("tipo", equalTo("RENTA"));
        como(dueno).body(Map.of("forma", "MAGIA")).when().put(base + escuela + "/forma").then().statusCode(400);

        // Mandados y viajes: ni se cambia a ellos ni ellos a otra cosa.
        como(dueno).body(Map.of("forma", "SERVICIO")).when().put(base + escuela + "/forma").then().statusCode(409)
                .body("mensaje", containsString("propio formulario"));
        como(dueno).when().get(base + "encarguitos").then().body("forma", equalTo("SERVICIO")).body("modoPedido", nullValue());
        como(dueno).body(Map.of("forma", "COMPRA")).when().put(base + "encarguitos/forma").then().statusCode(409);

        // Los que ya existían conservan su forma.
        como(dueno).when().get(base + "super-tapiceria").then().body("forma", equalTo("COTIZA"));
        como(dueno).when().get(base + "estudio-melgarejo").then().body("forma", equalTo("CITA"));
        como(dueno).when().get(base + "inflables").then().body("forma", equalTo("RENTA"));
    }
}
