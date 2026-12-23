package mx.sierrasurenlinea.modulos.escolar;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.RestAssured;
import io.restassured.config.JsonConfig;
import io.restassured.http.ContentType;
import io.restassured.path.json.config.JsonPathConfig;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.comparesEqualTo;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;

/** Cobranza escolar de punta a punta: colegiaturas con beca, recargos, pagos, cancelaciones y adeudos. */
@QuarkusTest
class CobranzaEscolarTest {

    private final List<String> creadas = new ArrayList<>();

    private static RequestSpecification como(String token) {
        return given().config(RestAssured.config().jsonConfig(
                        JsonConfig.jsonConfig().numberReturnType(JsonPathConfig.NumberReturnType.BIG_DECIMAL)))
                .auth().oauth2(token).contentType(ContentType.JSON);
    }

    private static org.hamcrest.Matcher<BigDecimal> pesos(String x) {
        return comparesEqualTo(new BigDecimal(x));
    }

    @AfterEach
    void borrarLasCreadas() {
        QuarkusTransaction.requiringNew().run(() -> {
            var em = Negocio.getEntityManager();
            for (String slug : creadas) {
                Negocio.porSlug(slug).ifPresent(n -> {
                    for (String sql : List.of(
                            "delete from escolar_pago_cargo where pago_id in (select id from escolar_pago where negocio_id = ?1)",
                            "delete from escolar_pago where negocio_id = ?1",
                            "delete from escolar_cargo where negocio_id = ?1",
                            "delete from escolar_beca where alumno_id in (select id from escolar_alumno where negocio_id = ?1)",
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

    private String escuela(String dueno, boolean conModulo) {
        Map<String, Object> m = new HashMap<>(Map.of("nombre", "Colegio con cobranza", "giro", "servicios", "whatsapp", "9511234567"));
        m.put("modulos", conModulo ? List.of("escolar") : List.of());
        String slug = como(dueno).body(m).when().post("/api/admin/negocios").then().statusCode(201).extract().path("slug");
        creadas.add(slug);
        return "/api/admin/negocios/" + slug + "/escolar";
    }

    private static int alumno(String dueno, String base, String nombre, String curp, int grupo) {
        int id = como(dueno).body(Map.of("nombre", nombre, "apellidoPaterno", "Pérez", "curp", curp))
                .when().post(base + "/alumnos").then().statusCode(201).extract().path("id");
        como(dueno).body(Map.of("grupoId", grupo)).when().post(base + "/alumnos/" + id + "/inscripcion").then().statusCode(200);
        return id;
    }

    @Test
    void sinElModuloNoHayCobranza() {
        String dueno = Sesiones.dueno();
        como(dueno).when().get(escuela(dueno, false) + "/cobranza/adeudos").then().statusCode(404);
    }

    @Test
    void colegiaturasBecasRecargosPagosYAdeudos() {
        String dueno = Sesiones.dueno();
        String base = escuela(dueno, true);
        String cob = base + "/cobranza";
        como(dueno).body(Map.of("activo", true, "rvoe", "PRI-1")).when().put(base + "/niveles/PRIMARIA").then().statusCode(200);
        int ciclo = como(dueno).body(Map.of("nombre", "2026-2027", "inicio", "2026-08-24", "fin", "2027-07-15", "actual", true))
                .when().post(base + "/ciclos").then().statusCode(201).extract().path("id");
        int grupo = como(dueno).body(Map.of("cicloId", ciclo, "nivel", "PRIMARIA", "grado", 3, "nombre", "A"))
                .when().post(base + "/grupos").then().statusCode(201).extract().path("id");
        int ana = alumno(dueno, base, "Ana", "LOSE150612MOCPNSA8", grupo);
        int juan = alumno(dueno, base, "Juan", "PEXJ200229HOCRXNA6", grupo);
        como(dueno).body(Map.of("nombre", "Rosa Pérez", "telefono", "9512223344", "parentesco", "MADRE", "paga", true))
                .when().post(base + "/alumnos/" + juan + "/tutores").then().statusCode(200);

        // Reglas: vence el día 10, recargo fijo de $100. Conceptos y beca de 50 % para Juan.
        como(dueno).when().get(cob + "/reglas").then().statusCode(200).body("diaLimite", equalTo(10));
        como(dueno).body(Map.of("diaLimite", 10, "recargoMonto", 100, "recargoPorcentaje", 0)).when().put(cob + "/reglas")
                .then().statusCode(200).body("recargoMonto", pesos("100"));
        int colegiatura = como(dueno).body(Map.of("nombre", "Colegiatura primaria", "tipo", "colegiatura", "nivel", "PRIMARIA",
                "monto", 2000, "activo", true)).when().post(cob + "/conceptos").then().statusCode(201).extract().path("id");
        int uniforme = como(dueno).body(Map.of("nombre", "Uniforme", "tipo", "OTRO", "monto", 350, "activo", true))
                .when().post(cob + "/conceptos").then().statusCode(201).extract().path("id");
        como(dueno).body(Map.of("nombre", "Uniforme", "tipo", "OTRO", "monto", 1, "activo", true))
                .when().post(cob + "/conceptos").then().statusCode(409);
        como(dueno).body(Map.of("porcentaje", 50, "motivo", "Hijo de maestra")).when().put(cob + "/alumnos/" + juan + "/beca")
                .then().statusCode(200).body("porcentaje", pesos("50"));

        // Colegiatura de septiembre (ya vencida) y de un mes futuro; generar dos veces no duplica.
        como(dueno).body(Map.of("conceptoId", colegiatura, "periodo", "2026-09")).when().post(cob + "/cargos/generar")
                .then().statusCode(200).body("generados", equalTo(2)).body("total", pesos("3000"));
        como(dueno).body(Map.of("conceptoId", colegiatura, "periodo", "2026-09")).when().post(cob + "/cargos/generar")
                .then().statusCode(200).body("generados", equalTo(0)).body("yaExistian", equalTo(2));
        como(dueno).body(Map.of("conceptoId", colegiatura, "periodo", "2099-01")).when().post(cob + "/cargos/generar")
                .then().statusCode(200).body("generados", equalTo(2));

        // Estado de cuenta de Ana: septiembre ya trae el recargo; uniforme suelto que vence hoy.
        como(dueno).when().get(cob + "/alumnos/" + juan).then().statusCode(200)
                .body("beca.porcentaje", pesos("50")).body("beca.motivo", equalTo("Hijo de maestra"));
        como(dueno).when().get(cob + "/alumnos/" + ana).then().statusCode(200)
                .body("beca", org.hamcrest.Matchers.nullValue())
                .body("saldo", pesos("4100")).body("saldoVencido", pesos("2100"))
                .body("cargos.find { it.periodo == '2026-09' }.recargo", pesos("100"))
                .body("cargos.find { it.periodo == '2026-09' }.descripcion", equalTo("Colegiatura primaria septiembre 2026"));
        como(dueno).body(Map.of("conceptoId", uniforme)).when().post(cob + "/alumnos/" + ana + "/cargos")
                .then().statusCode(200).body("saldo", pesos("4450"));

        // Pago de $2,500: cubre septiembre, el uniforme y $50 del mes futuro. Pagar de más no se acepta.
        int folio1 = como(dueno).body(Map.of("monto", 2500, "forma", "transferencia", "referencia", "SPEI 123"))
                .when().post(cob + "/alumnos/" + ana + "/pagos").then().statusCode(201)
                .body("folio", equalTo(1)).body("aplicado", hasSize(3))
                .body("aplicado[2].monto", pesos("50")).extract().path("id");
        como(dueno).body(Map.of("monto", 99999, "forma", "EFECTIVO")).when().post(cob + "/alumnos/" + ana + "/pagos")
                .then().statusCode(409);
        como(dueno).when().get(cob + "/alumnos/" + ana).then().statusCode(200)
                .body("saldo", pesos("1950")).body("saldoVencido", pesos("0")).body("pagos", hasSize(1));

        // Adeudos: solo Juan (su mitad de septiembre + recargo), con la tutora que paga.
        como(dueno).when().get(cob + "/adeudos").then().statusCode(200).body("", hasSize(1))
                .body("[0].alumno", equalTo("Juan Pérez")).body("[0].saldoVencido", pesos("1100"))
                .body("[0].tutor", equalTo("Rosa Pérez")).body("[0].grupo", equalTo("Primaria 3.º A"));

        // La lista de alumnos y el resumen del panel dicen lo mismo que la cobranza.
        como(dueno).when().get(base + "/alumnos").then().statusCode(200)
                .body("find { it.id == " + ana + " }.saldo", pesos("1950"))
                .body("find { it.id == " + ana + " }.saldoVencido", pesos("0"))
                .body("find { it.id == " + ana + " }.tutor", org.hamcrest.Matchers.nullValue())
                .body("find { it.id == " + juan + " }.saldoVencido", pesos("1100"))
                .body("find { it.id == " + juan + " }.tutor", equalTo("Rosa Pérez"))
                .body("find { it.id == " + juan + " }.portal", org.hamcrest.Matchers.nullValue());
        como(dueno).when().get(base + "/resumen").then().statusCode(200)
                .body("alumnos", equalTo(2)).body("grupos", equalTo(1))
                .body("alumnosConAdeudo", equalTo(1)).body("vencido", pesos("1100")).body("cobradoMes", pesos("2500"))
                .body("familias", equalTo(1)).body("familiasConPortal", equalTo(0));

        // Un cargo con pagos no se cancela; se cancela el pago, todo vuelve a deberse y el folio no se reusa.
        int uniformeAna = como(dueno).when().get(cob + "/alumnos/" + ana).then()
                .extract().path("cargos.find { it.concepto == 'Uniforme' }.id");
        como(dueno).when().post(cob + "/alumnos/" + ana + "/cargos/" + uniformeAna + "/cancelar").then().statusCode(409);
        como(dueno).body(Map.of("motivo", "Transferencia rebotada")).when().post(cob + "/pagos/" + folio1 + "/cancelar")
                .then().statusCode(200).body("estado", equalTo("CANCELADO"));
        como(dueno).when().get(base + "/resumen").then().statusCode(200).body("cobradoMes", pesos("0"));
        como(dueno).body(Map.of("motivo", "otra vez")).when().post(cob + "/pagos/" + folio1 + "/cancelar").then().statusCode(409);
        como(dueno).when().post(cob + "/alumnos/" + ana + "/cargos/" + uniformeAna + "/cancelar").then().statusCode(200)
                .body("saldo", pesos("4100"));
        como(dueno).when().get(cob + "/adeudos").then().statusCode(200).body("", hasSize(2))
                .body("[0].alumno", equalTo("Ana Pérez"));
        como(dueno).body(Map.of("monto", 100, "forma", "EFECTIVO")).when().post(cob + "/alumnos/" + ana + "/pagos")
                .then().statusCode(201).body("folio", equalTo(2));
    }
}
