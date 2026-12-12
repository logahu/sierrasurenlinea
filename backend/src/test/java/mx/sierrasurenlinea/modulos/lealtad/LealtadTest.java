package mx.sierrasurenlinea.modulos.lealtad;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;

@QuarkusTest
class LealtadTest {

    private static final String SLUG = "encarguitos";
    private static final String BASE = "/api/admin/negocios/" + SLUG + "/lealtad";

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    @AfterEach
    void apagar() {
        como(Sesiones.dueno()).body(config(false, 10)).when().put(BASE).then().statusCode(200);
    }

    private static Map<String, Object> config(boolean activo, int meta) {
        Map<String, Object> c = new HashMap<>();
        c.put("activo", activo);
        c.put("sellosActivo", true);
        c.put("sellosMeta", meta);
        c.put("puntosActivo", true);
        c.put("pesosPorPunto", 10);
        c.put("terminos", "Los puntos valen solo en Encarguitos.");
        return c;
    }

    /** Un encargo de $230 del cliente, hasta entregado. */
    private static int entregar(String dueno, String cliente) {
        Map<String, Object> m = new HashMap<>();
        m.put("negocio", SLUG);
        m.put("tipo", "Súper o mercado");
        m.put("modo", "MANDADO");
        m.put("nombre", "Cliente fiel");
        m.put("telefono", "+52 55 1234 5678");
        m.put("entregar", "Av. Juárez 10, frente al parque");
        m.put("zona", "Centro");
        m.put("total", 230);
        m.put("mensaje", "Hola Encarguitos, quiero hacer un encargo:\n*Qué necesito:* tortillas");
        int id = como(cliente).body(m).when().post("/api/pedidos").then().statusCode(201).extract().path("id");
        for (String e : new String[]{"ACEPTADO", "EN_CAMINO", "ENTREGADO"}) {
            como(dueno).body(Map.of("estado", e)).when().put("/api/admin/pedidos/" + id + "/estado")
                    .then().statusCode(200);
        }
        return id;
    }

    @Test
    void sellosPuntosYPremios() {
        String dueno = Sesiones.dueno();
        String telefono = Clientes.telefonoNuevo();
        String cliente = Clientes.registrar("Cliente fiel", telefono, "clave-cliente-1");

        // Apagado: el servicio no suma.
        como(dueno).body(config(false, 2)).when().put(BASE).then().statusCode(200).body("activo", equalTo(false));
        entregar(dueno, cliente);
        como(dueno).when().get(BASE + "/clientes/" + telefono).then().statusCode(200)
                .body("saldo.puntos", equalTo(0)).body("saldo.sellos", equalTo(0));

        // Sin sellos ni puntos no se puede activar.
        Map<String, Object> nada = config(true, 2);
        nada.put("sellosActivo", false);
        nada.put("puntosActivo", false);
        como(dueno).body(nada).when().put(BASE).then().statusCode(400);

        // Activo, meta de 2 servicios, 1 punto por cada $10: dos servicios de $230 = 2 sellos y 46 puntos.
        como(dueno).body(config(true, 2)).when().put(BASE).then().statusCode(200).body("activo", equalTo(true));
        entregar(dueno, cliente);
        entregar(dueno, cliente);
        como(cliente).when().get("/api/clientes/yo/lealtad/" + SLUG).then().statusCode(200)
                .body("saldo.puntos", equalTo(46)).body("saldo.sellos", equalTo(2))
                .body("saldo.gratisDisponibles", equalTo(1)).body("programa.sellosMeta", equalTo(2));
        como(cliente).when().get("/api/clientes/yo/lealtad").then().statusCode(200)
                .body("find { it.negocioSlug == 'encarguitos' }.saldo.puntos", equalTo(46));

        // Premio de 40 puntos, solo hay uno.
        Map<String, Object> taza = new HashMap<>();
        taza.put("nombre", "Taza personalizada");
        taza.put("descripcion", "Con tu nombre");
        taza.put("puntos", 40);
        taza.put("existencias", 1);
        taza.put("activa", true);
        taza.put("orden", 1);
        int premio = como(dueno).body(taza).when().post(BASE + "/recompensas").then().statusCode(201)
                .extract().path("id");
        given().when().get("/api/negocios/" + SLUG + "/lealtad").then().statusCode(200)
                .body("premios.find { it.id == " + premio + " }.puntos", equalTo(40));

        // El cliente canjea: se apartan los puntos y se acaba la existencia.
        como(cliente).body(Map.of("recompensaId", premio)).when().post("/api/clientes/yo/lealtad/" + SLUG + "/canjes")
                .then().statusCode(201).body("saldo.puntos", equalTo(6));
        como(cliente).body(Map.of("recompensaId", premio)).when().post("/api/clientes/yo/lealtad/" + SLUG + "/canjes")
                .then().statusCode(409);

        // El negocio lo cancela: regresan los puntos y la taza.
        int canje = como(dueno).when().get(BASE + "/canjes").then().statusCode(200)
                .body("size()", greaterThanOrEqualTo(1))
                .extract().path("find { it.clienteTelefono == '" + telefono + "' }.id");
        como(dueno).body(Map.of("estado", "CANCELADO")).when().put(BASE + "/canjes/" + canje).then().statusCode(200);
        como(dueno).body(Map.of("estado", "ENTREGADO")).when().put(BASE + "/canjes/" + canje).then().statusCode(409);
        como(dueno).when().get(BASE + "/recompensas").then().statusCode(200)
                .body("find { it.id == " + premio + " }.existencias", equalTo(1));

        // Lo vuelve a pedir y ahora sí se le entrega.
        como(cliente).body(Map.of("recompensaId", premio)).when().post("/api/clientes/yo/lealtad/" + SLUG + "/canjes")
                .then().statusCode(201);
        int canje2 = como(dueno).when().get(BASE + "/canjes").then().statusCode(200)
                .extract().path("find { it.clienteTelefono == '" + telefono + "' }.id");
        como(dueno).body(Map.of("estado", "ENTREGADO")).when().put(BASE + "/canjes/" + canje2).then().statusCode(200)
                .body("estado", equalTo("ENTREGADO"));

        // Servicio gratis: descuenta la meta; el pedido gratis no suma sello ni puntos.
        int gratis = como(cliente).body(Map.of("negocio", SLUG, "tipo", "Súper o mercado", "modo", "MANDADO",
                        "nombre", "Cliente fiel", "telefono", "+52 55 1234 5678", "entregar", "Av. Juárez 10, centro",
                        "zona", "Centro", "total", 100,
                        "mensaje", "Hola Encarguitos, quiero hacer un encargo:\n*Qué necesito:* pan"))
                .when().post("/api/pedidos").then().statusCode(201).extract().path("id");
        String folio = como(dueno).when().get("/api/admin/pedidos").then().statusCode(200)
                .extract().path("find { it.id == " + gratis + " }.folio");
        como(dueno).body(Map.of("folio", folio)).when().post(BASE + "/clientes/" + telefono + "/gratis")
                .then().statusCode(200).body("saldo.sellos", equalTo(0)).body("saldo.gratisDisponibles", equalTo(0));
        como(dueno).body(Map.of()).when().post(BASE + "/clientes/" + telefono + "/gratis").then().statusCode(409);
        for (String e : new String[]{"ACEPTADO", "EN_CAMINO", "ENTREGADO"}) {
            como(dueno).body(Map.of("estado", e)).when().put("/api/admin/pedidos/" + gratis + "/estado")
                    .then().statusCode(200);
        }
        como(dueno).when().get(BASE + "/clientes/" + telefono).then().statusCode(200)
                .body("saldo.sellos", equalTo(0)).body("saldo.puntos", equalTo(6));

        // Ajustes: con motivo y sin dejar el saldo negativo.
        como(dueno).body(Map.of("puntos", -10, "sellos", 0, "motivo", "Error")).when()
                .post(BASE + "/clientes/" + telefono + "/ajuste").then().statusCode(409);
        como(dueno).body(Map.of("puntos", 4, "sellos", 1, "motivo", "Compensación por retraso")).when()
                .post(BASE + "/clientes/" + telefono + "/ajuste").then().statusCode(200)
                .body("saldo.puntos", equalTo(10)).body("saldo.sellos", equalTo(1))
                .body("movimientos", hasSize(greaterThanOrEqualTo(6)));

        // Los clientes no entran al panel y los desconocidos no tienen tarjeta.
        como(cliente).when().get(BASE).then().statusCode(403);
        como(dueno).when().get(BASE + "/clientes/5500000000").then().statusCode(404);
    }
}
