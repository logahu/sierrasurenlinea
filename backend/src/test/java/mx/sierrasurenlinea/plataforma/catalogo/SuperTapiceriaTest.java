package mx.sierrasurenlinea.plataforma.catalogo;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;

/** Super Tapicería: trabajos con fotos y cotización por WhatsApp (sin carrito). */
@QuarkusTest
class SuperTapiceriaTest {

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    private static String probador() {
        String dueno = Sesiones.dueno();
        String tel = Clientes.telefonoNuevo();
        String token = Clientes.registrar("Probador tapicería", tel, "clave-cliente-1");
        int id = como(dueno).when().get("/api/admin/clientes?q=" + tel).then().extract().path("clientes[0].id");
        como(dueno).body(Map.of("probador", true)).when().put("/api/admin/clientes/" + id + "/probador")
                .then().statusCode(200);
        return token;
    }

    @Test
    void naceEnPruebasConSuUbicacionYSuPerfilDeGoogle() {
        given().when().get("/api/negocios/super-tapiceria").then().statusCode(404);
        given().when().get("/api/negocios").then().body("slug", not(hasItem("super-tapiceria")));

        como(probador()).when().get("/api/negocios/super-tapiceria").then().statusCode(200)
                .body("nombre", equalTo("Super Tapicería"))
                .body("estado", equalTo("PRUEBAS"))
                .body("modoPedido", equalTo("COTIZA"))
                .body("giro.slug", equalTo("talleres"))
                .body("whatsapp", equalTo("5219516537941"))
                .body("horario", equalTo("Lun a sáb, 8:00 a 19:00"))
                .body("atencionEnLocal", equalTo(true))
                .body("referencias", equalTo("A la altura de Luz Estela"))
                .body("lat", notNullValue())
                .body("lng", notNullValue())
                .body("googleMapsUrl", containsString("maps.google.com"))
                .body("categorias.slug", hasItem("muebles"))
                .body("videoPresentacion", equalTo("aMSvIW2byac"))
                .body("videoInicio", equalTo(21))
                .body("videoFin", equalTo(31))
                .body("videosProceso", hasItem("JLoxk6vEe-0"));
    }

    @Test
    void susTrabajosTraenFotosDeAntesYDespuesYSeCotizan() {
        como(probador()).when().get("/api/negocios/super-tapiceria/productos").then().statusCode(200)
                .body("$", hasSize(21))
                .body("find { it.nombre == 'Cabecera y base de cama' }.caracteristicas", hasItem("Trabajo terminado"))
                .body("precio", everyItem(equalTo(0f)))
                .body("find { it.nombre == 'Asiento de camioneta' }.galeria", hasSize(2))
                .body("find { it.nombre == 'Asiento de camioneta' }.galeria[0]", containsString("antes"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void elPanelGuardaSusDatosAunqueSuPortadaEsteEnSuCarpetaDeImagenes() {
        // Su portada es img/super-tapiceria/logo.webp: guardar sin cambiarla no debe rechazarse.
        String dueno = Sesiones.dueno();
        Map<String, Object> m = new java.util.HashMap<>(como(dueno).when().get("/api/admin/negocios/super-tapiceria")
                .then().statusCode(200).body("portadaUrl", equalTo("img/super-tapiceria/logo.webp"))
                .extract().as(Map.class));
        Object inicio = m.get("videoInicio"), fin = m.get("videoFin");
        try {
            m.put("videoInicio", 53);
            m.put("videoFin", 70);
            como(dueno).body(m).when().put("/api/admin/negocios/super-tapiceria").then().statusCode(200)
                    .body("videoInicio", equalTo(53)).body("videoFin", equalTo(70));
            // Pero no una imagen de fuera ni con «..».
            Map<String, Object> x = new java.util.HashMap<>(m);
            x.put("portadaUrl", "img/../secreto.png");
            como(dueno).body(x).when().put("/api/admin/negocios/super-tapiceria").then().statusCode(400);
        } finally {
            m.put("videoInicio", inicio);
            m.put("videoFin", fin);
            como(dueno).body(m).when().put("/api/admin/negocios/super-tapiceria").then().statusCode(200);
        }
    }

    @Test
    void noRecibePedidosConCarrito() {
        String probador = probador();
        int producto = como(probador).when().get("/api/negocios/super-tapiceria/productos").then()
                .extract().path("[0].id");
        como(probador).body(Map.of("negocio", "super-tapiceria",
                        "lineas", List.of(Map.of("productoId", producto, "cantidad", 1)),
                        "entrega", "RECOGER", "mensaje", "Hola"))
                .when().post("/api/pedidos/carrito").then().statusCode(400);
    }
}
