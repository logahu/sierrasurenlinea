package mx.sierrasurenlinea.plataforma.catalogo.resource;

import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.catalogo.model.Categoria;
import mx.sierrasurenlinea.plataforma.catalogo.model.Producto;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;

@QuarkusTest
class CatalogoAdminTest {

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    private static Map<String, Object> producto(String nombre, Object precio, Number categoriaId) {
        Map<String, Object> m = new HashMap<>();
        m.put("nombre", nombre);
        m.put("descripcion", "  Hecho a mano  ");
        m.put("precio", precio);
        m.put("unidadPrecio", "");
        m.put("caracteristicas", List.of("Tallos: 12", " ", "Con | tarjeta"));
        m.put("categoriaId", categoriaId);
        m.put("destacado", false);
        return m;
    }

    /** Las pruebas no deben dejar datos que cambien los conteos de otras pruebas. */
    private static void borrar(Number productoId, Number categoriaId) {
        QuarkusTransaction.requiringNew().run(() -> {
            if (productoId != null) {
                Producto.delete("id", productoId.longValue());
            }
            if (categoriaId != null) {
                Categoria.delete("id", categoriaId.longValue());
            }
        });
    }

    @Test
    void altaDeCategoriaYProductoQueSeVeEnElSitio() {
        String dueno = Sesiones.dueno();
        Integer categoriaId = null;
        Integer productoId = null;
        try {
            categoriaId = como(dueno).body(Map.of("nombre", "Arreglos de Temporada"))
                    .when().post("/api/admin/negocios/turamohoy/categorias")
                    .then().statusCode(201)
                    .body("slug", equalTo("arreglos-de-temporada"))
                    .body("orden", greaterThanOrEqualTo(1))
                    .extract().path("id");
            // Mismo nombre: otro slug, no choca.
            Integer otra = como(dueno).body(Map.of("nombre", "Arreglos de temporada"))
                    .when().post("/api/admin/negocios/turamohoy/categorias")
                    .then().statusCode(201).body("slug", equalTo("arreglos-de-temporada-2"))
                    .extract().path("id");
            borrar(null, otra);

            productoId = como(dueno).body(producto("Ramo de cempasúchil", 350, categoriaId))
                    .when().post("/api/admin/negocios/turamohoy/productos")
                    .then().statusCode(201)
                    .body("descripcion", equalTo("Hecho a mano"))
                    .body("unidadPrecio", equalTo(null))
                    .body("caracteristicas", equalTo(List.of("Tallos: 12", "Con / tarjeta")))
                    .body("disponible", equalTo(true))
                    .body("imagenUrl", not(equalTo(null)))
                    .extract().path("id");

            given().when().get("/api/negocios/turamohoy/productos?categoria=arreglos-de-temporada")
                    .then().statusCode(200)
                    .body("nombre", hasItem("Ramo de cempasúchil"));

            // Ocultarlo lo quita del sitio, pero el panel lo sigue mostrando.
            como(dueno).body(Map.of("disponible", false))
                    .when().put("/api/admin/negocios/turamohoy/productos/" + productoId + "/disponible")
                    .then().statusCode(200).body("disponible", equalTo(false));
            given().when().get("/api/productos/" + productoId).then().statusCode(404);
            como(dueno).when().get("/api/admin/negocios/turamohoy/productos")
                    .then().statusCode(200).body("id", hasItem(productoId));

            // Editar precio y nombre.
            Map<String, Object> cambios = producto("Ramo de cempasúchil grande", "420.50", categoriaId);
            cambios.put("disponible", true);
            cambios.put("destacado", true);
            como(dueno).body(cambios)
                    .when().put("/api/admin/negocios/turamohoy/productos/" + productoId)
                    .then().statusCode(200)
                    .body("precio", equalTo(420.5f))
                    .body("destacado", equalTo(true))
                    .body("disponible", equalTo(true));
            given().when().get("/api/productos/" + productoId)
                    .then().statusCode(200).body("nombre", equalTo("Ramo de cempasúchil grande"));
        } finally {
            borrar(productoId, categoriaId);
        }
    }

    @Test
    void unServicioDuraHastaVeinticuatroBloques() {
        String dueno = Sesiones.dueno();
        Integer categoria = como(dueno).when().get("/api/admin/negocios/turamohoy/categorias")
                .then().statusCode(200).extract().path("[0].id");
        Integer productoId = null;
        try {
            // Bloques de 15 min: un Set Volumen de 2 h 30 min son 10 bloques; el tope son 6 h = 24.
            Map<String, Object> largo = producto("Servicio de seis horas", 950, categoria);
            largo.put("bloquesCita", 24);
            productoId = como(dueno).body(largo)
                    .when().post("/api/admin/negocios/turamohoy/productos")
                    .then().statusCode(201).body("bloquesCita", equalTo(24))
                    .extract().path("id");
            largo.put("bloquesCita", 25);
            como(dueno).body(largo)
                    .when().post("/api/admin/negocios/turamohoy/productos")
                    .then().statusCode(400);
        } finally {
            borrar(productoId, null);
        }
    }

    @Test
    void validaPrecioYCategoria() {
        String dueno = Sesiones.dueno();
        Integer categoriaDeOtro = como(dueno).when().get("/api/admin/negocios/belleza/categorias")
                .then().statusCode(200).extract().path("[0].id");
        Integer categoria = como(dueno).when().get("/api/admin/negocios/turamohoy/categorias")
                .then().statusCode(200).extract().path("[0].id");

        como(dueno).body(producto("Negativo", -1, categoria))
                .when().post("/api/admin/negocios/turamohoy/productos")
                .then().statusCode(400);
        como(dueno).body(producto("Tres decimales", "10.123", categoria))
                .when().post("/api/admin/negocios/turamohoy/productos")
                .then().statusCode(400);
        como(dueno).body(producto("Categoría ajena", 10, categoriaDeOtro))
                .when().post("/api/admin/negocios/turamohoy/productos")
                .then().statusCode(400)
                .body("mensaje", containsString("no es de"));
        // Un producto de otro negocio no se edita por la ruta de este.
        Integer productoDeOtro = como(dueno).when().get("/api/admin/negocios/belleza/productos")
                .then().extract().path("[0].id");
        como(dueno).when().get("/api/admin/negocios/turamohoy/productos/" + productoDeOtro)
                .then().statusCode(404);
    }

    @Test
    void soloSeEliminaUnaCategoriaSinProductos() {
        String dueno = Sesiones.dueno();
        Integer vacia = null;
        Integer conProducto = null;
        Integer productoId = null;
        try {
            vacia = como(dueno).body(Map.of("nombre", "Categoría por borrar"))
                    .when().post("/api/admin/negocios/turamohoy/categorias")
                    .then().statusCode(201).extract().path("id");
            conProducto = como(dueno).body(Map.of("nombre", "Categoría con producto"))
                    .when().post("/api/admin/negocios/turamohoy/categorias")
                    .then().statusCode(201).extract().path("id");
            productoId = como(dueno).body(producto("Ramo que se queda", 100, conProducto))
                    .when().post("/api/admin/negocios/turamohoy/productos")
                    .then().statusCode(201).extract().path("id");

            // Con productos (aunque estén ocultos) no se borra: primero hay que moverlos.
            como(dueno).when().delete("/api/admin/negocios/turamohoy/categorias/" + conProducto)
                    .then().statusCode(409).body("mensaje", containsString("1 producto"));
            // Por la ruta de otro negocio no se encuentra.
            como(dueno).when().delete("/api/admin/negocios/belleza/categorias/" + vacia)
                    .then().statusCode(400);

            como(dueno).when().delete("/api/admin/negocios/turamohoy/categorias/" + vacia)
                    .then().statusCode(204);
            como(dueno).when().get("/api/admin/negocios/turamohoy/categorias")
                    .then().statusCode(200).body("id", not(hasItem(vacia)));
            vacia = null;
        } finally {
            borrar(productoId, conProducto);
            borrar(null, vacia);
        }
    }

    @Test
    void soloSeEliminaUnProductoQueNuncaSePidio() {
        String dueno = Sesiones.dueno();
        Integer categoria = como(dueno).when().get("/api/admin/negocios/turamohoy/categorias")
                .then().extract().path("[0].id");
        Integer libre = null;
        Integer pedido = null;
        try {
            libre = como(dueno).body(producto("Ramo por borrar", 100, categoria))
                    .when().post("/api/admin/negocios/turamohoy/productos")
                    .then().statusCode(201).extract().path("id");
            pedido = como(dueno).body(producto("Ramo ya pedido", 100, categoria))
                    .when().post("/api/admin/negocios/turamohoy/productos")
                    .then().statusCode(201).extract().path("id");
            ligarAUnPedido(pedido);

            // Ya está en un pedido: no se borra, se oculta.
            como(dueno).when().delete("/api/admin/negocios/turamohoy/productos/" + pedido)
                    .then().statusCode(409).body("mensaje", containsString("ocúltalo"));
            // Por la ruta de otro negocio no existe.
            como(dueno).when().delete("/api/admin/negocios/belleza/productos/" + libre)
                    .then().statusCode(404);

            como(dueno).when().delete("/api/admin/negocios/turamohoy/productos/" + libre)
                    .then().statusCode(204);
            como(dueno).when().get("/api/admin/negocios/turamohoy/productos")
                    .then().statusCode(200).body("id", not(hasItem(libre)));
            libre = null;
        } finally {
            Integer ligado = pedido;
            QuarkusTransaction.requiringNew().run(() -> {
                if (ligado != null) {
                    Producto.getEntityManager().createNativeQuery("delete from pedido_linea where producto_id = ?1")
                            .setParameter(1, ligado.longValue()).executeUpdate();
                }
            });
            borrar(pedido, null);
            borrar(libre, null);
        }
    }

    /** Un renglón de pedido que apunta al producto, colgado de un pedido cualquiera que ya exista. */
    private static void ligarAUnPedido(Integer productoId) {
        String cliente = mx.sierrasurenlinea.plataforma.clientes.Clientes.nuevo("Prueba borrar producto");
        Map<String, Object> m = new HashMap<>();
        m.put("negocio", "encarguitos");
        m.put("tipo", "Súper o mercado");
        m.put("modo", "MANDADO");
        m.put("nombre", "Prueba borrar producto");
        m.put("telefono", "+52 55 1234 5678");
        m.put("entregar", "Av. Juárez 10, frente al parque");
        m.put("zona", "Centro");
        m.put("total", 100);
        m.put("mensaje", "Hola, quiero hacer un encargo:\n*Qué necesito:* un ramo");
        Integer pedidoId = como(cliente).body(m).when().post("/api/pedidos").then().statusCode(201).extract().path("id");
        QuarkusTransaction.requiringNew().run(() -> Producto.getEntityManager().createNativeQuery(
                        "insert into pedido_linea (pedido_id, producto_id, nombre, cantidad, precio_unitario, orden)"
                                + " values (?1, ?2, 'Ramo ya pedido', 1, 100, 99)")
                .setParameter(1, pedidoId.longValue()).setParameter(2, productoId.longValue()).executeUpdate());
    }

    @Test
    void elEncargadoSoloEditaElCatalogoDeSuNegocio() {
        String dueno = Sesiones.dueno();
        int id = como(dueno)
                .body(Map.of("telefono", mx.sierrasurenlinea.plataforma.clientes.Clientes.telefonoNuevo(), "nombre", "Encargada inflables", "correo", "inflables@sierrasur.local",
                        "contrasena", "clave-segura-1", "negocioSlug", "inflables"))
                .when().post("/api/admin/usuarios").then().statusCode(201).extract().path("id");
        try {
            String encargado = Sesiones.entrar("inflables@sierrasur.local", "clave-segura-1");
            como(encargado).when().get("/api/admin/negocios/inflables/productos").then().statusCode(200);
            como(encargado).when().get("/api/admin/negocios/turamohoy/productos").then().statusCode(403);
            como(encargado).body(Map.of("nombre", "Intrusa"))
                    .when().post("/api/admin/negocios/turamohoy/categorias").then().statusCode(403);
            como(encargado).when().delete("/api/admin/negocios/turamohoy/categorias/1").then().statusCode(403);
            como(encargado).when().delete("/api/admin/negocios/turamohoy/productos/1").then().statusCode(403);

            // Ocultar y volver a mostrar uno de los suyos.
            Integer suyo = como(encargado).when().get("/api/admin/negocios/inflables/productos")
                    .then().extract().path("[0].id");
            como(encargado).body(Map.of("disponible", false))
                    .when().put("/api/admin/negocios/inflables/productos/" + suyo + "/disponible")
                    .then().statusCode(200);
            como(encargado).body(Map.of("disponible", true))
                    .when().put("/api/admin/negocios/inflables/productos/" + suyo + "/disponible")
                    .then().statusCode(200).body("disponible", equalTo(true));
        } finally {
            como(dueno).body(Map.of("nombre", "Encargada inflables", "activo", false))
                    .when().put("/api/admin/usuarios/" + id).then().statusCode(200);
        }
    }

    @Test
    void elTopeDeAdelantoSeEditaEnEncarguitos() {
        String dueno = Sesiones.dueno();
        given().when().get("/api/negocios/encarguitos").then().statusCode(200).body("topeAdelanto", equalTo(500));
        @SuppressWarnings("unchecked")
        Map<String, Object> datos = new HashMap<>(como(dueno).when().get("/api/admin/negocios/encarguitos")
                .then().statusCode(200).extract().as(Map.class));
        try {
            datos.put("topeAdelanto", 800);
            como(dueno).body(datos).when().put("/api/admin/negocios/encarguitos")
                    .then().statusCode(200).body("topeAdelanto", equalTo(800));
            given().when().get("/api/negocios/encarguitos").then().body("topeAdelanto", equalTo(800));
            datos.put("topeAdelanto", -5);
            como(dueno).body(datos).when().put("/api/admin/negocios/encarguitos").then().statusCode(400);
        } finally {
            datos.put("topeAdelanto", 500);
            como(dueno).body(datos).when().put("/api/admin/negocios/encarguitos").then().statusCode(200);
        }
    }

    @Test
    void slugsLegibles() {
        assertEquals("ramos-y-arreglos", mx.sierrasurenlinea.plataforma.catalogo.CatalogoDeNegocio.slug("  Ramos y Arreglos! "));
        assertEquals("nino-feliz", mx.sierrasurenlinea.plataforma.catalogo.CatalogoDeNegocio.slug("Niño feliz"));
        assertEquals("categoria", mx.sierrasurenlinea.plataforma.catalogo.CatalogoDeNegocio.slug("¡¡!!"));
    }

    @Test
    void autosConGaleriaDeFotos() {
        given().when().get("/api/negocios/autos")
                .then().statusCode(200)
                .body("categorias.slug", org.hamcrest.Matchers.contains("autos", "suv", "pickups"));

        String dueno = Sesiones.dueno();
        String foto1 = como(dueno).body(Map.of("tipo", "image/webp", "bytes", 90_000))
                .when().post("/api/admin/negocios/autos/fotos").then().statusCode(200).extract().path("url");
        String foto2 = como(dueno).body(Map.of("tipo", "image/webp", "bytes", 90_000))
                .when().post("/api/admin/negocios/autos/fotos").then().statusCode(200).extract().path("url");
        @SuppressWarnings("unchecked")
        Map<String, Object> auto = new HashMap<>(como(dueno).when().get("/api/admin/negocios/autos/productos/43")
                .then().statusCode(200).extract().as(Map.class));
        try {
            auto.put("galeria", List.of(foto1, foto2, foto1));
            como(dueno).body(auto).when().put("/api/admin/negocios/autos/productos/43")
                    .then().statusCode(200).body("galeria", equalTo(List.of(foto1, foto2)));
            given().when().get("/api/productos/43").then().statusCode(200).body("galeria", equalTo(List.of(foto1, foto2)));

            // Fotos de otro negocio no entran en la galería.
            auto.put("galeria", List.of(foto1.replace("/autos/", "/turamohoy/")));
            como(dueno).body(auto).when().put("/api/admin/negocios/autos/productos/43").then().statusCode(400);
        } finally {
            auto.put("galeria", List.of());
            como(dueno).body(auto).when().put("/api/admin/negocios/autos/productos/43")
                    .then().statusCode(200).body("galeria", equalTo(List.of()));
        }
    }
}
