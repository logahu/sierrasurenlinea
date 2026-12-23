package mx.sierrasurenlinea.modulos.tablero;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.catalogo.model.VisitaDia;
import mx.sierrasurenlinea.plataforma.catalogo.model.VisitanteDia;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;

@QuarkusTest
class TableroTest {

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    private static void visitar(String ruta) {
        given().contentType(ContentType.JSON).body(Map.of("ruta", ruta, "contar", true))
                .when().post("/api/visitas").then().statusCode(200);
    }

    @Test
    void muestraVisitasYPedidosDelPeriodo() {
        int producto = given().when().get("/api/negocios/turamohoy/productos").then().extract().path("[0].id");
        visitar("/turamohoy");
        visitar("/turamohoy/producto/" + producto);
        visitar("/turamohoy/producto/" + producto);
        String cliente = Clientes.nuevo("Tablero");
        como(cliente).body(Map.of("negocio", "turamohoy", "lineas", List.of(Map.of("productoId", producto, "cantidad", 1)),
                        "entrega", "RECOGER", "mensaje", "Hola"))
                .when().post("/api/pedidos/carrito").then().statusCode(201);

        String dueno = Sesiones.dueno();
        como(dueno).when().get("/api/admin/tablero").then().statusCode(200)
                .body("dias", equalTo(30))
                .body("serie", hasSize(30))
                .body("visitas", greaterThanOrEqualTo(3))
                .body("pedidos", greaterThanOrEqualTo(1))
                .body("serie[29].visitas", greaterThanOrEqualTo(3))
                .body("negocios.find { it.slug == 'turamohoy' }.visitas", greaterThanOrEqualTo(3))
                .body("negocios.find { it.slug == 'turamohoy' }.pedidos", greaterThanOrEqualTo(1))
                .body("productos.id", hasItem(producto));
        como(dueno).when().get("/api/admin/tablero?dias=7&negocio=belleza").then().statusCode(200)
                .body("serie", hasSize(7))
                .body("negocios.slug", everyItem(equalTo("belleza")));
    }

    private static void visitantes(int haceDias, int diasDesde, String origen, long total) {
        VisitanteDia v = VisitanteDia.nuevo("inflables", VisitaDia.hoy().minusDays(haceDias), diasDesde, origen);
        v.total = total;
        v.persist();
    }

    @Test
    void cadaVisitanteCuentaUnaVezPorPeriodoEnSuPrimerOrigen() {
        QuarkusTransaction.requiringNew().run(() -> {
            visitantes(100, 90, "otro", 1);     // antes del periodo de 30 días y del anterior
            visitantes(40, 90, "facebook", 5);  // periodo anterior de 30
            visitantes(20, 20, "whatsapp", 2);  // dos de ellos regresaron
            visitantes(3, 17, "directo", 2);    // y otra vez: en 30 días ya estaban contados
            visitantes(3, 90, "google", 4);     // nuevos
            visitantes(6, 7, "qr", 1);          // justo el primer día del periodo de 7
        });
        try {
            String dueno = Sesiones.dueno();
            como(dueno).when().get("/api/admin/tablero?dias=30&negocio=inflables").then().statusCode(200)
                    // El de «qr» vino hace 13 días, dentro del periodo: no es nuevo.
                    .body("visitantes", equalTo(6))
                    .body("visitantesPrevios", equalTo(5))
                    .body("visitantesDesde", equalTo(VisitaDia.hoy().minusDays(100).toString()))
                    .body("origenes.origen", equalTo(List.of("google", "whatsapp")))
                    .body("origenes.visitantes", equalTo(List.of(4, 2)))
                    .body("negocios[0].visitantes", equalTo(6));
            como(dueno).when().get("/api/admin/tablero?dias=7&negocio=inflables").then().statusCode(200)
                    .body("visitantes", equalTo(7))
                    .body("origenes.origen", equalTo(List.of("google", "directo", "qr")));
            como(dueno).when().get("/api/admin/tablero?dias=30").then().statusCode(200)
                    .body("negocios.find { it.slug == 'inflables' }.visitantes", equalTo(6));
        } finally {
            QuarkusTransaction.requiringNew().run(() -> VisitanteDia.delete("ambito", "inflables"));
        }
    }

    @Test
    void elEncargadoVeSoloSuNegocio() {
        String dueno = Sesiones.dueno();
        int id = como(dueno).body(Map.of("telefono", mx.sierrasurenlinea.plataforma.clientes.Clientes.telefonoNuevo(), "nombre", "Encargada tablero", "correo", "tablero@sierrasur.local",
                        "contrasena", "clave-segura-1", "negocioSlug", "belleza"))
                .when().post("/api/admin/usuarios").then().statusCode(201).extract().path("id");
        try {
            String encargada = Sesiones.entrar("tablero@sierrasur.local", "clave-segura-1");
            como(encargada).when().get("/api/admin/tablero?negocio=turamohoy").then().statusCode(200)
                    .body("negocios.slug", everyItem(equalTo("belleza")))
                    .body("productos.negocioSlug", everyItem(equalTo("belleza")));
            como(Clientes.nuevo("Curioso tablero")).when().get("/api/admin/tablero").then().statusCode(403);
        } finally {
            como(dueno).body(Map.of("nombre", "Encargada tablero", "activo", false))
                    .when().put("/api/admin/usuarios/" + id).then().statusCode(200);
        }
    }
}
