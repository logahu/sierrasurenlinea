package mx.turamohoy.cobros;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;
import mx.turamohoy.admin.Sesiones;
import mx.turamohoy.agenda.Agenda;
import mx.turamohoy.clientes.Clientes;
import mx.turamohoy.pedidos.Pedido;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class CobrosTest {

    private static final String SLUG = "estudio-melgarejo";
    private static final String BASE = "/api/admin/negocios/" + SLUG + "/cobros";

    @Inject
    MercadoPago mp;

    @Inject
    Cobros cobros;

    private Integer empleado;

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    @BeforeEach
    void lunes() {
        Agenda.reloj = Clock.fixed(LocalDateTime.of(2026, 11, 16, 9, 30).atZone(Agenda.ZONA).toInstant(), Agenda.ZONA);
    }

    @AfterEach
    void limpiar() {
        Agenda.reloj = Clock.system(Agenda.ZONA);
        String dueno = Sesiones.dueno();
        Map<String, Object> apagado = new HashMap<>();
        apagado.put("anticipoActivo", false);
        apagado.put("anticipoMinutos", 20);
        apagado.put("msiActivo", false);
        como(dueno).body(apagado).when().put(BASE + "/configuracion").then().statusCode(200);
        como(dueno).when().delete(BASE + "/conexion").then().statusCode(200);
        if (empleado != null) {
            como(dueno).body(Map.of("nombre", "x", "activo", false))
                    .when().put("/api/admin/negocios/" + SLUG + "/equipo/" + empleado).then().statusCode(200);
        }
    }

    private void conectar(String dueno) {
        String url = como(dueno).when().post(BASE + "/conexion").then().statusCode(200)
                .body("url", containsString("/api/mercadopago/oauth?code=SIMULADO&state=")).extract().path("url");
        URI u = URI.create(url);
        String regreso = given().urlEncodingEnabled(false).redirects().follow(false).when().get(u.getRawPath() + "?" + u.getRawQuery())
                .then().statusCode(303).extract().header("Location");
        assertTrue(regreso.endsWith("/admin/negocios/" + SLUG + "/cobros/configuracion?mp=conectado"), regreso);
    }

    private static void configurar(String dueno, boolean anticipo) {
        Map<String, Object> c = new HashMap<>();
        c.put("anticipoActivo", anticipo);
        c.put("anticipoMonto", 200);
        c.put("anticipoMinutos", 20);
        c.put("msiActivo", true);
        c.put("msiMinimo", 3000);
        c.put("msiPlazos", List.of(6, 3, 5));
        c.put("politica", "Si cancelas con 24 horas te devolvemos el anticipo.");
        como(dueno).body(c).when().put(BASE + "/configuracion").then().statusCode(200)
                .body("msiPlazos", equalTo(List.of(3, 6))).body("anticipoActivo", equalTo(anticipo));
    }

    private static String cobro(String dueno, int monto, boolean soloUnPago) {
        return como(dueno).body(Map.of("clienteNombre", "María Pérez", "clienteTelefono", "951 123 4567",
                        "concepto", "Ortodoncia", "monto", monto, "soloUnPago", soloUnPago))
                .when().post(BASE + "/pagos").then().statusCode(201)
                .body("estado", equalTo("PENDIENTE")).body("enlace", containsString("/pago/"))
                .extract().path("token");
    }

    @Test
    void conectaMercadoPagoYCobraUnTratamientoAMeses() {
        String dueno = Sesiones.dueno();
        como(dueno).when().get(BASE + "/configuracion").then().statusCode(200)
                .body("disponible", equalTo(true)).body("conectado", equalTo(false));
        // Sin cuenta conectada no se puede cobrar.
        como(dueno).body(Map.of("clienteNombre", "A", "concepto", "B", "monto", 500))
                .when().post(BASE + "/pagos").then().statusCode(409);

        conectar(dueno);
        como(dueno).when().get(BASE + "/configuracion").then()
                .body("conectado", equalTo(true)).body("cuenta", equalTo("cuenta-simulada@mercadopago"));
        configurar(dueno, false);

        // $6,000: un solo pago o 3 y 6 meses. $1,000 (abajo del mínimo) o «solo un pago»: solo un pago.
        String t = cobro(dueno, 6000, false);
        given().when().get("/api/pagos/" + t).then().statusCode(200)
                .body("cliente", equalTo("María")).body("opciones.cuotas", equalTo(List.of(1, 3, 6)))
                .body("opciones[2].detalle", containsString("$1,000 al mes"));
        given().when().get("/api/pagos/" + cobro(dueno, 1000, false)).then().body("opciones.cuotas", equalTo(List.of(1)));
        given().when().get("/api/pagos/" + cobro(dueno, 6000, true)).then().body("opciones.cuotas", equalTo(List.of(1)));

        given().contentType(ContentType.JSON).body(Map.of("cuotas", 9))
                .when().post("/api/pagos/" + t + "/checkout").then().statusCode(400);
        given().contentType(ContentType.JSON).body(Map.of("cuotas", 6))
                .when().post("/api/pagos/" + t + "/checkout").then().statusCode(200)
                .body("url", containsString("/pago/" + t + "?simulado=6"));

        // Un pago rechazado deja el cobro pendiente; uno aprobado lo cierra.
        given().contentType(ContentType.JSON).body(Map.of("cuotas", 6, "estado", "rejected"))
                .when().post("/api/pagos/" + t + "/simulacion").then().statusCode(200)
                .body("estado", equalTo("PENDIENTE")).body("mpEstado", equalTo("rejected"));
        given().contentType(ContentType.JSON).body(Map.of("cuotas", 6))
                .when().post("/api/pagos/" + t + "/simulacion").then().statusCode(200)
                .body("estado", equalTo("APROBADO")).body("forma", equalTo("6 meses sin intereses"))
                .body("opciones", hasSize(0));
        given().contentType(ContentType.JSON).body(Map.of("cuotas", 1))
                .when().post("/api/pagos/" + t + "/checkout").then().statusCode(409);

        Integer id = como(dueno).when().get(BASE + "/pagos?estado=APROBADO").then().statusCode(200)
                .extract().path("find { it.token == '" + t + "' }.id");
        como(dueno).when().post(BASE + "/pagos/" + id + "/reembolso").then().statusCode(200)
                .body("estado", equalTo("REEMBOLSADO"));
    }

    @Test
    void unPagoDeOtroCobroNoCuentaYElEncargadoDeOtroNegocioNoEntra() {
        String dueno = Sesiones.dueno();
        conectar(dueno);
        configurar(dueno, false);
        String a = cobro(dueno, 500, false);
        String b = cobro(dueno, 500, false);
        String pagoDeB = mp.simularPago(b, new java.math.BigDecimal("500.00"), 1, "approved", "debit_card");
        given().contentType(ContentType.JSON).body(Map.of("pagoId", pagoDeB))
                .when().post("/api/pagos/" + a + "/verificacion").then().statusCode(200).body("estado", equalTo("PENDIENTE"));
        // El aviso de Mercado Pago solo es una pista: se consulta el pago y se valida la referencia.
        given().contentType(ContentType.JSON).body("{\"type\":\"payment\",\"data\":{\"id\":\"" + pagoDeB + "\"}}")
                .when().post("/api/mercadopago/aviso/" + b).then().statusCode(200);
        given().when().get("/api/pagos/" + b).then().body("estado", equalTo("APROBADO"))
                .body("forma", equalTo("Un pago · tarjeta de débito"));
        given().when().get("/api/pagos/no-existe").then().statusCode(404);
    }

    @Test
    void laCitaConAnticipoSeConfirmaAlPagarYSeLiberaSiVence() {
        String dueno = Sesiones.dueno();
        conectar(dueno);
        configurar(dueno, true);
        empleado = como(dueno).body(Map.of("nombre", "Dra. Cobros Prueba", "telefono", Clientes.telefonoNuevo(),
                        "contrasena", "clave-empleado-1", "especialidades", "Valoración"))
                .when().post("/api/admin/negocios/" + SLUG + "/equipo").then().statusCode(201).extract().path("id");

        String telCliente = Clientes.telefonoNuevo();
        String cliente = Clientes.registrar("Paciente Cobros", telCliente, "clave-cliente-1");
        Object idCliente = como(dueno).when().get("/api/admin/clientes?q=" + telCliente).then().extract().path("clientes[0].id");
        como(dueno).body(Map.of("probador", true)).when().put("/api/admin/clientes/" + idCliente + "/probador").then().statusCode(200);
        Object producto = como(cliente).when().get("/api/negocios/" + SLUG + "/productos").then().statusCode(200)
                .extract().jsonPath().getList("id").get(0);

        // Aparta a las 15:00 con la doctora: queda por pagar.
        var r = como(cliente).body(cita(producto, "15:00")).when().post("/api/pedidos/carrito").then().statusCode(201)
                .body("pago", notNullValue()).extract();
        String pago = r.path("pago");
        Long pedido = ((Number) r.path("id")).longValue();
        assertEquals(Pedido.POR_PAGAR, estado(pedido));
        given().when().get("/api/pagos/" + pago).then().body("tipo", equalTo("ANTICIPO"))
                .body("monto", equalTo(200.0f)).body("cita", containsString("15:00"))
                .body("opciones.cuotas", equalTo(List.of(1))).body("politica", containsString("24 horas"));
        given().contentType(ContentType.JSON).body(Map.of("cuotas", 1))
                .when().post("/api/pagos/" + pago + "/simulacion").then().body("estado", equalTo("APROBADO"))
                .body("folio", notNullValue());
        assertEquals(Pedido.NUEVO, estado(pedido));

        // Otra a las 16:00 que no se paga: al vencer se cancela y el horario vuelve a estar libre.
        var r2 = como(cliente).body(cita(producto, "16:00")).when().post("/api/pedidos/carrito").then().statusCode(201).extract();
        Long pedido2 = ((Number) r2.path("id")).longValue();
        como(cliente).body(cita(producto, "16:00")).when().post("/api/pedidos/carrito").then().statusCode(409);
        assertTrue(cobros.vencer(Instant.now().plusSeconds(3600)) >= 1);
        assertEquals(Pedido.CANCELADO, estado(pedido2));
        given().when().get("/api/pagos/" + (String) r2.path("pago")).then().body("estado", equalTo("VENCIDO"))
                .body("opciones", hasSize(0));
        como(cliente).body(cita(producto, "16:00")).when().post("/api/pedidos/carrito").then().statusCode(201);

        // Sin anticipo, la cita entra directo como nueva.
        configurar(dueno, false);
        var r3 = como(cliente).body(cita(producto, "17:00")).when().post("/api/pedidos/carrito").then().statusCode(201)
                .body("pago", nullValue()).extract();
        assertEquals(Pedido.NUEVO, estado(((Number) r3.path("id")).longValue()));
    }

    private Map<String, Object> cita(Object producto, String hora) {
        Map<String, Object> c = new HashMap<>();
        c.put("fecha", "2026-11-16");
        c.put("hora", hora);
        c.put("empleadoId", empleado);
        return Map.of("negocio", SLUG, "lineas", List.of(Map.of("productoId", producto, "cantidad", 1)),
                "mensaje", "Hola, quiero una cita", "cita", c);
    }

    private static String estado(Long pedido) {
        return QuarkusTransaction.requiringNew().call(() -> Pedido.<Pedido>findById(pedido).estado);
    }
}
