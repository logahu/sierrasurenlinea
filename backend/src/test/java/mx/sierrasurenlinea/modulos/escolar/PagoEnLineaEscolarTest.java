package mx.sierrasurenlinea.modulos.escolar;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;

/**
 * Pago de colegiaturas desde el portal de padres, con Mercado Pago simulado: el tutor elige qué paga,
 * al aprobarse queda un recibo con folio aplicado a los cargos, un pago tardío de un enlace cancelado
 * queda como diferencia y un reembolso cancela el recibo.
 */
@QuarkusTest
class PagoEnLineaEscolarTest {

    private final List<String> creadas = new ArrayList<>();

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    @AfterEach
    void borrarLasCreadas() {
        QuarkusTransaction.requiringNew().run(() -> {
            var em = Negocio.getEntityManager();
            for (String slug : creadas) {
                Negocio.porSlug(slug).ifPresent(n -> {
                    for (String sql : List.of(
                            "delete from escolar_pago_en_linea where negocio_id = ?1",
                            "delete from escolar_pago_cargo where pago_id in (select id from escolar_pago where negocio_id = ?1)",
                            "delete from escolar_pago where negocio_id = ?1",
                            "delete from pago where negocio_id = ?1",
                            "delete from negocio_cobro where negocio_id = ?1",
                            "delete from escolar_cargo where negocio_id = ?1",
                            "delete from escolar_concepto where negocio_id = ?1",
                            "delete from escolar_cobranza_config where negocio_id = ?1",
                            "delete from escolar_inscripcion where negocio_id = ?1",
                            "delete from escolar_alumno_tutor where alumno_id in (select id from escolar_alumno where negocio_id = ?1)",
                            "delete from escolar_tutor where negocio_id = ?1",
                            "delete from escolar_alumno where negocio_id = ?1",
                            "delete from escolar_grupo where negocio_id = ?1",
                            "delete from escolar_ciclo where negocio_id = ?1",
                            "delete from escolar_nivel where negocio_id = ?1",
                            "delete from bitacora where negocio_id = ?1",
                            "delete from negocio_modulo where negocio_id = ?1",
                            "delete from negocio where id = ?1")) {
                        em.createNativeQuery(sql).setParameter(1, n.id).executeUpdate();
                    }
                });
            }
        });
        creadas.clear();
    }

    private static void conectarMercadoPago(String dueno, String slug) {
        String url = como(dueno).when().post("/api/admin/negocios/" + slug + "/cobros/conexion").then().statusCode(200)
                .extract().path("url");
        URI u = URI.create(url);
        given().urlEncodingEnabled(false).redirects().follow(false).when().get(u.getRawPath() + "?" + u.getRawQuery())
                .then().statusCode(303);
    }

    private static int concepto(String dueno, String base, String nombre, int monto) {
        return como(dueno).body(Map.of("nombre", nombre, "tipo", "OTRO", "monto", monto, "activo", true))
                .when().post(base + "/cobranza/conceptos").then().statusCode(201).extract().path("id");
    }

    private static void simularPago(String token) {
        given().contentType(ContentType.JSON).body(Map.of("cuotas", 1)).when().post("/api/pagos/" + token + "/simulacion")
                .then().statusCode(200).body("estado", equalTo("APROBADO"));
    }

    @Test
    void elTutorPagaEnLineaYQuedaElReciboEnLaEscuela() {
        String dueno = Sesiones.dueno();
        Map<String, Object> m = new HashMap<>(Map.of("nombre", "Colegio pago en línea", "giro", "servicios", "whatsapp", "9511234567"));
        m.put("modulos", List.of("escolar"));
        String slug = como(dueno).body(m).when().post("/api/admin/negocios").then().statusCode(201).extract().path("slug");
        creadas.add(slug);
        String base = "/api/admin/negocios/" + slug + "/escolar";
        int ana = como(dueno).body(Map.of("nombre", "Ana", "apellidoPaterno", "Pérez", "curp", "LOSE150612MOCPNSA8"))
                .when().post(base + "/alumnos").then().statusCode(201).extract().path("id");
        int luis = como(dueno).body(Map.of("nombre", "Luis", "apellidoPaterno", "Ruiz", "curp", "MARL160304MOCRPSA6"))
                .when().post(base + "/alumnos").then().statusCode(201).extract().path("id");
        String tel = Clientes.telefonoNuevo();
        int maria = como(dueno).body(Map.of("nombre", "María López", "telefono", tel, "parentesco", "MADRE", "paga", true))
                .when().post(base + "/alumnos/" + ana + "/tutores").then().statusCode(200).extract().path("tutores[0].id");
        int colegiatura = concepto(dueno, base, "Colegiatura enero", 2500);
        int uniforme = concepto(dueno, base, "Uniforme", 350);
        como(dueno).body(Map.of("conceptoId", colegiatura)).when().post(base + "/cobranza/alumnos/" + ana + "/cargos").then().statusCode(200);
        como(dueno).body(Map.of("conceptoId", uniforme)).when().post(base + "/cobranza/alumnos/" + ana + "/cargos").then().statusCode(200);
        como(dueno).body(Map.of("conceptoId", uniforme)).when().post(base + "/cobranza/alumnos/" + luis + "/cargos").then().statusCode(200);
        List<Integer> cargos = como(dueno).when().get(base + "/cobranza/alumnos/" + ana).then().statusCode(200)
                .extract().path("cargos.id");
        int cargoColegiatura = como(dueno).when().get(base + "/cobranza/alumnos/" + ana).then()
                .extract().path("cargos.find { it.descripcion.startsWith('Colegiatura') }.id");
        int cargoDeLuis = como(dueno).when().get(base + "/cobranza/alumnos/" + luis).then().extract().path("cargos[0].id");

        String codigo = como(dueno).when().post(base + "/tutores/" + maria + "/invitacion").then().statusCode(200).extract().path("codigo");
        String mama = Clientes.registrar("María López", tel, "clave-cliente-1");
        como(mama).body(Map.of("codigo", codigo)).when().post("/api/clientes/yo/escuela/vincular").then().statusCode(200);
        String hijo = "/api/clientes/yo/escuela/hijos/" + ana;

        // Sin cuenta de Mercado Pago, la escuela no recibe pagos en línea.
        como(mama).when().get(hijo).then().statusCode(200).body("pagoEnLinea", equalTo(false));
        como(mama).body(Map.of("cargos", List.of())).when().post(hijo + "/pago").then().statusCode(409);

        conectarMercadoPago(dueno, slug);
        como(mama).when().get(hijo).then().body("pagoEnLinea", equalTo(true));

        // Cargos ajenos o ya pagados no se cobran; Luis no es su hijo.
        como(mama).body(Map.of("cargos", List.of(cargoDeLuis))).when().post(hijo + "/pago").then().statusCode(404);
        como(mama).body(Map.of("cargos", List.of())).when().post("/api/clientes/yo/escuela/hijos/" + luis + "/pago").then().statusCode(404);

        // Primero elige solo la colegiatura; luego cambia de opinión y paga todo: el primer enlace se cancela.
        String soloColegiatura = como(mama).body(Map.of("cargos", List.of(cargoColegiatura))).when().post(hijo + "/pago")
                .then().statusCode(200).extract().path("token");
        given().when().get("/api/pagos/" + soloColegiatura).then().statusCode(200)
                .body("monto", equalTo(2500.0f)).body("tipo", equalTo("COBRO"))
                .body("regreso", equalTo("/cuenta/escuela/" + ana))
                .body("concepto", containsString("Colegiatura enero"));
        String todo = como(mama).body(Map.of("cargos", List.of())).when().post(hijo + "/pago").then().statusCode(200)
                .extract().path("token");
        given().when().get("/api/pagos/" + soloColegiatura).then().body("estado", equalTo("CANCELADO"));
        given().when().get("/api/pagos/" + todo).then().body("monto", equalTo(2850.0f)).body("estado", equalTo("PENDIENTE"));

        // Mercado Pago lo aprueba: recibo con folio, forma EN_LINEA, y los dos cargos pagados.
        simularPago(todo);
        simularPago(todo);
        como(dueno).when().get(base + "/cobranza/alumnos/" + ana).then().statusCode(200)
                .body("pagos", hasSize(1))
                .body("pagos[0].forma", equalTo("EN_LINEA"))
                .body("pagos[0].folio", equalTo(1))
                .body("pagos[0].monto", equalTo(2850.0f))
                .body("pagos[0].referencia", startsWith("Mercado Pago "))
                .body("cargos.estado", everyItem(equalTo("PAGADO")))
                .body("saldo", equalTo(0.0f));
        como(mama).when().get(hijo).then().body("cuenta.pagos", hasSize(1));
        como(mama).body(Map.of("cargos", List.of())).when().post(hijo + "/pago").then().statusCode(409);

        // El enlace cancelado se pagó de todos modos (p. ej. un ticket de OXXO): queda como diferencia.
        simularPago(soloColegiatura);
        como(dueno).when().get(base + "/cobranza/alumnos/" + ana).then()
                .body("pagos", hasSize(2))
                .body("pagos.find { it.folio == 2 }.referencia", containsString("$2500.00 sin aplicar"))
                .body("pagos.find { it.folio == 2 }.aplicado", hasSize(0));

        // Los dos se ven en la lista de pagos en línea, con lo que quedó sin aplicar.
        como(dueno).when().get(base + "/cobranza/pagos-en-linea").then().statusCode(200).body("", hasSize(2))
                .body("find { it.folio == 1 }.alumnoId", equalTo(ana)).body("find { it.folio == 1 }.tutor", equalTo("María López"))
                .body("find { it.folio == 1 }.sinAplicar", equalTo(0.0f)).body("find { it.folio == 2 }.sinAplicar", equalTo(2500.0f))
                .body("reembolsado", everyItem(equalTo(false)));

        // En caja no se cancela: el dinero está en Mercado Pago.
        int folio1 = como(dueno).when().get(base + "/cobranza/alumnos/" + ana).then().extract().path("pagos.find { it.folio == 1 }.id");
        como(dueno).body(Map.of("motivo", "Error")).when().post(base + "/cobranza/pagos/" + folio1 + "/cancelar").then().statusCode(409)
                .body("mensaje", containsString("reembólsalo en Cobros en línea"));

        // Reembolso desde Cobros en línea: el recibo se cancela y los cargos vuelven a deberse.
        int idDelCobro = como(dueno).when().get("/api/admin/negocios/" + slug + "/cobros/pagos?estado=APROBADO").then().statusCode(200)
                .extract().path("find { it.token == '" + todo + "' }.id");
        como(dueno).when().post("/api/admin/negocios/" + slug + "/cobros/pagos/" + idDelCobro + "/reembolso").then().statusCode(200);
        como(dueno).when().get(base + "/cobranza/alumnos/" + ana).then()
                .body("pagos.find { it.folio == 1 }.estado", equalTo("CANCELADO"))
                .body("pagos.find { it.folio == 1 }.motivoCancelacion", equalTo("Reembolsado en Mercado Pago"))
                .body("cargos.estado", everyItem(equalTo("PENDIENTE")))
                .body("cargos", hasSize(cargos.size()));
        como(dueno).when().get(base + "/cobranza/alumnos/" + ana).then().body("pagos.forma", everyItem(not(equalTo("EFECTIVO"))));
        como(dueno).when().get(base + "/cobranza/pagos-en-linea").then().body("find { it.folio == 1 }.reembolsado", equalTo(true));
        como(dueno).when().get(base + "/cobranza/pagos/" + folio1 + "/recibo").then().statusCode(200)
                .body("escuela", equalTo("Colegio pago en línea")).body("tutor", equalTo("María López"))
                .body("pago.estado", equalTo("CANCELADO")).body("pago.aplicado", hasSize(2));
    }
}
