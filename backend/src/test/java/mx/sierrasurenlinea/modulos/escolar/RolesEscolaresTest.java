package mx.sierrasurenlinea.modulos.escolar;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;

/**
 * Personal de la escuela de punta a punta: el encargado da de alta maestros y caja; el maestro solo
 * pasa lista y califica lo suyo; caja solo cobra; nadie entra a otra escuela.
 */
@QuarkusTest
class RolesEscolaresTest {

    private static final String CONTRASENA = "clave-de-prueba-123";
    private final List<String> creadas = new ArrayList<>();

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    private static String telefono() {
        return "95" + (10_000_000 + ThreadLocalRandom.current().nextInt(89_999_999));
    }

    @AfterEach
    void borrarLasCreadas() {
        QuarkusTransaction.requiringNew().run(() -> {
            var em = Negocio.getEntityManager();
            for (String slug : creadas) {
                Negocio.porSlug(slug).ifPresent(n -> {
                    for (String sql : List.of(
                            "delete from escolar_asignacion where negocio_id = ?1",
                            "delete from escolar_pago_cargo where pago_id in (select id from escolar_pago where negocio_id = ?1)",
                            "delete from escolar_pago where negocio_id = ?1",
                            "delete from escolar_cargo where negocio_id = ?1",
                            "delete from escolar_concepto where negocio_id = ?1",
                            "delete from escolar_cobranza_config where negocio_id = ?1",
                            "delete from escolar_calificacion where inscripcion_id in (select id from escolar_inscripcion where negocio_id = ?1)",
                            "delete from escolar_asistencia where inscripcion_id in (select id from escolar_inscripcion where negocio_id = ?1)",
                            "delete from escolar_periodo where negocio_id = ?1",
                            "delete from escolar_materia where negocio_id = ?1",
                            "delete from escolar_inscripcion where negocio_id = ?1",
                            "delete from escolar_alumno where negocio_id = ?1",
                            "delete from escolar_grupo where negocio_id = ?1",
                            "delete from escolar_ciclo where negocio_id = ?1",
                            "delete from escolar_nivel where negocio_id = ?1",
                            "delete from bitacora where negocio_id = ?1",
                            "delete from usuario where negocio_id = ?1",
                            "delete from negocio_modulo where negocio_id = ?1",
                            "delete from negocio where id = ?1")) {
                        em.createNativeQuery(sql).setParameter(1, n.id).executeUpdate();
                    }
                });
            }
        });
        creadas.clear();
    }

    private String escuela(String dueno, String nombre) {
        Map<String, Object> m = new HashMap<>(Map.of("nombre", nombre, "giro", "servicios", "whatsapp", "9511234567"));
        m.put("modulos", List.of("escolar"));
        String slug = como(dueno).body(m).when().post("/api/admin/negocios").then().statusCode(201).extract().path("slug");
        creadas.add(slug);
        return slug;
    }

    private static int persona(String token, String base, String nombre, String tel, String rol) {
        return como(token).body(Map.of("nombre", nombre, "telefono", tel, "rol", rol, "contrasena", CONTRASENA))
                .when().post(base + "/personal").then().statusCode(201).body("rol", equalTo(rol.toUpperCase())).extract().path("id");
    }

    @Test
    void maestrosYCajaSoloHacenLoSuyo() {
        String dueno = Sesiones.dueno();
        String slug = escuela(dueno, "Colegio con personal de prueba");
        String base = "/api/admin/negocios/" + slug + "/escolar";
        String ac = base + "/academico";
        como(dueno).body(Map.of("activo", true, "rvoe", "PRI-1")).when().put(base + "/niveles/PRIMARIA").then().statusCode(200);
        int ciclo = como(dueno).body(Map.of("nombre", "2026-2027", "inicio", "2026-08-24", "fin", "2027-07-15", "actual", true))
                .when().post(base + "/ciclos").then().statusCode(201).extract().path("id");
        int tercero = como(dueno).body(Map.of("cicloId", ciclo, "nivel", "PRIMARIA", "grado", 3, "nombre", "A"))
                .when().post(base + "/grupos").then().statusCode(201).extract().path("id");
        int cuarto = como(dueno).body(Map.of("cicloId", ciclo, "nivel", "PRIMARIA", "grado", 4, "nombre", "A"))
                .when().post(base + "/grupos").then().statusCode(201).extract().path("id");
        int espanol3 = como(dueno).body(Map.of("nivel", "PRIMARIA", "grado", 3, "nombre", "Español", "orden", 1, "activa", true))
                .when().post(ac + "/materias").then().statusCode(201).extract().path("id");
        int mate4 = como(dueno).body(Map.of("nivel", "PRIMARIA", "grado", 4, "nombre", "Matemáticas", "orden", 1, "activa", true))
                .when().post(ac + "/materias").then().statusCode(201).extract().path("id");
        int espanol4 = como(dueno).body(Map.of("nivel", "PRIMARIA", "grado", 4, "nombre", "Español", "orden", 2, "activa", true))
                .when().post(ac + "/materias").then().statusCode(201).extract().path("id");
        como(dueno).when().post(ac + "/periodos/trimestres").then().statusCode(200);
        int t1 = como(dueno).when().get(ac + "/periodos").then().extract().path("[0].id");
        int ana = como(dueno).body(Map.of("nombre", "Ana", "apellidoPaterno", "Pérez", "curp", "LOSE150612MOCPNSA8"))
                .when().post(base + "/alumnos").then().statusCode(201).extract().path("id");
        como(dueno).body(Map.of("grupoId", tercero)).when().post(base + "/alumnos/" + ana + "/inscripcion").then().statusCode(200);
        int lucia = como(dueno).body(Map.of("nombre", "Lucía", "apellidoPaterno", "Martínez", "curp", "MARL160304MOCRPSA6"))
                .when().post(base + "/alumnos").then().statusCode(201).extract().path("id");
        como(dueno).body(Map.of("grupoId", cuarto)).when().post(base + "/alumnos/" + lucia + "/inscripcion").then().statusCode(200);
        int uniforme = como(dueno).body(Map.of("nombre", "Uniforme", "tipo", "OTRO", "monto", 350, "activo", true))
                .when().post(base + "/cobranza/conceptos").then().statusCode(201).extract().path("id");

        // El encargado da de alta al personal y asigna grupos.
        String telEnc = telefono();
        como(dueno).body(Map.of("nombre", "Encargada Escuela", "telefono", telEnc, "rol", "ENCARGADO", "negocioSlug", slug,
                "contrasena", CONTRASENA)).when().post("/api/admin/usuarios").then().statusCode(201);
        String encargada = Sesiones.entrar(telEnc, CONTRASENA);
        String telTitular = telefono();
        String telMate = telefono();
        String telCaja = telefono();
        int titular = persona(encargada, base, "Profa. Rosa", telTitular, "MAESTRO");
        int maestroMate = persona(encargada, base, "Profe Luis", telMate, "maestro");
        persona(encargada, base, "Caja Marta", telCaja, "CAJA");
        como(encargada).body(Map.of("nombre", "X", "telefono", telefono(), "rol", "ENCARGADO", "contrasena", CONTRASENA))
                .when().post(base + "/personal").then().statusCode(400);
        como(encargada).body(Map.of("grupoId", tercero)).when().post(base + "/personal/" + titular + "/asignaciones")
                .then().statusCode(200).body("asignaciones[0].materia", equalTo("Todas las materias"));
        como(encargada).body(Map.of("grupoId", cuarto, "materiaId", mate4)).when().post(base + "/personal/" + maestroMate + "/asignaciones")
                .then().statusCode(200);
        como(encargada).body(Map.of("grupoId", cuarto, "materiaId", mate4)).when().post(base + "/personal/" + maestroMate + "/asignaciones")
                .then().statusCode(409);
        como(encargada).body(Map.of("grupoId", tercero, "materiaId", mate4)).when().post(base + "/personal/" + maestroMate + "/asignaciones")
                .then().statusCode(400);
        como(encargada).when().get(base + "/personal").then().statusCode(200).body("", hasSize(3));

        // Maestro titular: su grupo con todas sus materias; pasa lista y califica ahí, no en 4.º.
        String rosa = Sesiones.entrar(telTitular, CONTRASENA);
        como(rosa).when().get(base + "/personal/mis-grupos").then().statusCode(200)
                .body("grupo", contains("Primaria 3.º A")).body("[0].todas", equalTo(true)).body("[0].materias.nombre", contains("Español"));
        como(rosa).when().get(ac + "/periodos").then().statusCode(200);
        como(rosa).body(Map.of("fecha", "2026-12-10", "registros", List.of(Map.of("alumnoId", ana, "estado", "FALTA"))))
                .when().put(ac + "/grupos/" + tercero + "/asistencia").then().statusCode(200);
        como(rosa).queryParam("fecha", "2026-12-10").when().get(ac + "/grupos/" + cuarto + "/asistencia").then().statusCode(403);
        como(rosa).body(Map.of("materiaId", espanol3, "periodoId", t1, "calificaciones", List.of(Map.of("alumnoId", ana, "valor", 9))))
                .when().put(ac + "/grupos/" + tercero + "/calificaciones").then().statusCode(200);
        como(rosa).queryParam("materia", mate4).queryParam("periodo", t1).when().get(ac + "/grupos/" + cuarto + "/calificaciones")
                .then().statusCode(403);

        // Maestro de una materia: solo esa materia en ese grupo.
        String luis = Sesiones.entrar(telMate, CONTRASENA);
        como(luis).when().get(base + "/personal/mis-grupos").then().statusCode(200)
                .body("[0].todas", equalTo(false)).body("[0].materias.nombre", contains("Matemáticas"));
        como(luis).body(Map.of("materiaId", mate4, "periodoId", t1, "calificaciones", List.of(Map.of("alumnoId", lucia, "valor", 8))))
                .when().put(ac + "/grupos/" + cuarto + "/calificaciones").then().statusCode(200);
        como(luis).body(Map.of("materiaId", espanol4, "periodoId", t1, "calificaciones", List.of(Map.of("alumnoId", lucia, "valor", 8))))
                .when().put(ac + "/grupos/" + cuarto + "/calificaciones").then().statusCode(403).body(containsString("no está a tu cargo"));

        // Los maestros no administran nada ni cobran.
        for (String path : List.of(base + "/niveles", base + "/resumen", base + "/alumnos", base + "/personal", base + "/cobranza/adeudos",
                ac + "/faltas", ac + "/alumnos/" + ana + "/boleta")) {
            como(rosa).when().get(path).then().statusCode(403);
        }
        como(rosa).body(Map.of("nombre", "X", "tipo", "OTRO", "monto", 1, "activo", true)).when().post(base + "/cobranza/conceptos").then().statusCode(403);

        // Caja: busca, ve la cuenta, carga, cobra y ve adeudos; nada académico ni de reglas.
        String marta = Sesiones.entrar(telCaja, CONTRASENA);
        como(marta).queryParam("q", "ana").when().get(base + "/alumnos").then().statusCode(200).body("", hasSize(1));
        como(marta).when().get(base + "/alumnos/" + ana).then().statusCode(200);
        como(marta).body(Map.of("conceptoId", uniforme)).when().post(base + "/cobranza/alumnos/" + ana + "/cargos").then().statusCode(200)
                .body("saldo", equalTo(350.0f));
        como(marta).body(Map.of("monto", 350, "forma", "EFECTIVO")).when().post(base + "/cobranza/alumnos/" + ana + "/pagos")
                .then().statusCode(201).body("folio", equalTo(1));
        como(marta).when().get(base + "/cobranza/adeudos").then().statusCode(200);
        como(marta).when().get(base + "/cobranza/conceptos").then().statusCode(200);
        int pago = como(dueno).when().get(base + "/cobranza/alumnos/" + ana).then().extract().path("pagos[0].id");
        // Da el recibo que cobró, con su nombre, y ve lo que pagaron en línea; el maestro no.
        como(marta).when().get(base + "/cobranza/pagos/" + pago + "/recibo").then().statusCode(200)
                .body("cobro", equalTo("Caja Marta")).body("grupo", equalTo("Primaria 3.º A")).body("pago.folio", equalTo(1))
                .body("pago.aplicado", hasSize(1));
        como(marta).when().get(base + "/cobranza/pagos-en-linea").then().statusCode(200).body("", hasSize(0));
        como(rosa).when().get(base + "/cobranza/pagos/" + pago + "/recibo").then().statusCode(403);
        como(rosa).when().get(base + "/cobranza/pagos-en-linea").then().statusCode(403);
        como(marta).body(Map.of("motivo", "x")).when().post(base + "/cobranza/pagos/" + pago + "/cancelar").then().statusCode(403);
        como(marta).body(Map.of("porcentaje", 50)).when().put(base + "/cobranza/alumnos/" + ana + "/beca").then().statusCode(403);
        como(marta).when().get(base + "/cobranza/reglas").then().statusCode(403);
        como(marta).queryParam("fecha", "2026-12-10").when().get(ac + "/grupos/" + tercero + "/asistencia").then().statusCode(403);
        como(marta).body(Map.of("nombre", "Otra", "apellidoPaterno", "X", "curp", "PEXJ200229HOCRXNA6")).when().post(base + "/alumnos").then().statusCode(403);

        // Nadie del personal entra a otra escuela.
        String otra = escuela(dueno, "Otro colegio de prueba");
        como(marta).when().get("/api/admin/negocios/" + otra + "/escolar/alumnos").then().statusCode(403);
        como(dueno).when().get("/api/admin/negocios/" + otra + "/escolar/cobranza/pagos/" + pago + "/recibo").then().statusCode(404);
        como(rosa).when().get("/api/admin/negocios/" + otra + "/escolar/personal/mis-grupos").then().statusCode(403);

        // Sin acceso, el maestro ya no entra.
        como(encargada).body(Map.of("nombre", "Profa. Rosa", "activo", false)).when().put(base + "/personal/" + titular).then().statusCode(200)
                .body("activo", equalTo(false));
        como(rosa).when().get(base + "/personal/mis-grupos").then().statusCode(401);
    }
}
