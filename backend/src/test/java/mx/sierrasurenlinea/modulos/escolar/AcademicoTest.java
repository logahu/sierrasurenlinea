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
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;

/** Lo académico de punta a punta: materias, trimestres, calificaciones, pase de lista, faltas y boleta. */
@QuarkusTest
class AcademicoTest {

    private final List<String> creadas = new ArrayList<>();

    private static RequestSpecification como(String token) {
        return given().config(RestAssured.config().jsonConfig(
                        JsonConfig.jsonConfig().numberReturnType(JsonPathConfig.NumberReturnType.BIG_DECIMAL)))
                .auth().oauth2(token).contentType(ContentType.JSON);
    }

    private static org.hamcrest.Matcher<BigDecimal> num(String x) {
        return comparesEqualTo(new BigDecimal(x));
    }

    @AfterEach
    void borrarLasCreadas() {
        QuarkusTransaction.requiringNew().run(() -> {
            var em = Negocio.getEntityManager();
            for (String slug : creadas) {
                Negocio.porSlug(slug).ifPresent(n -> {
                    for (String sql : List.of(
                            "delete from escolar_calificacion where inscripcion_id in (select id from escolar_inscripcion where negocio_id = ?1)",
                            "delete from escolar_asistencia where inscripcion_id in (select id from escolar_inscripcion where negocio_id = ?1)",
                            "delete from escolar_periodo where negocio_id = ?1",
                            "delete from escolar_materia where negocio_id = ?1",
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

    private String escuela(String dueno) {
        Map<String, Object> m = new HashMap<>(Map.of("nombre", "Colegio académico de prueba", "giro", "servicios", "whatsapp", "9511234567"));
        m.put("modulos", List.of("escolar"));
        String slug = como(dueno).body(m).when().post("/api/admin/negocios").then().statusCode(201).extract().path("slug");
        creadas.add(slug);
        return "/api/admin/negocios/" + slug + "/escolar";
    }

    private static int alumno(String dueno, String base, String nombre, String paterno, String curp, int grupo) {
        int id = como(dueno).body(Map.of("nombre", nombre, "apellidoPaterno", paterno, "curp", curp))
                .when().post(base + "/alumnos").then().statusCode(201).extract().path("id");
        como(dueno).body(Map.of("grupoId", grupo)).when().post(base + "/alumnos/" + id + "/inscripcion").then().statusCode(200);
        return id;
    }

    private static Map<String, Object> cal(int alumno, Object valor, String obs) {
        Map<String, Object> m = new HashMap<>();
        m.put("alumnoId", alumno);
        m.put("valor", valor);
        m.put("observacion", obs);
        return m;
    }

    private static Map<String, Object> lista(int alumno, String estado, String nota) {
        Map<String, Object> m = new HashMap<>();
        m.put("alumnoId", alumno);
        m.put("estado", estado);
        m.put("nota", nota);
        return m;
    }

    @Test
    void materiasTrimestresCalificacionesAsistenciaYBoleta() {
        String dueno = Sesiones.dueno();
        String base = escuela(dueno);
        String ac = base + "/academico";
        como(dueno).body(Map.of("activo", true, "rvoe", "PRI-9", "cct", "20PPR0001A")).when().put(base + "/niveles/PRIMARIA").then().statusCode(200);
        como(dueno).body(Map.of("activo", true)).when().put(base + "/niveles/PREESCOLAR").then().statusCode(200);
        int ciclo = como(dueno).body(Map.of("nombre", "2026-2027", "inicio", "2026-08-24", "fin", "2027-07-15", "actual", true))
                .when().post(base + "/ciclos").then().statusCode(201).extract().path("id");
        int tercero = como(dueno).body(Map.of("cicloId", ciclo, "nivel", "PRIMARIA", "grado", 3, "nombre", "A"))
                .when().post(base + "/grupos").then().statusCode(201).extract().path("id");
        int kinder = como(dueno).body(Map.of("cicloId", ciclo, "nivel", "PREESCOLAR", "grado", 2, "nombre", "A"))
                .when().post(base + "/grupos").then().statusCode(201).extract().path("id");
        int ana = alumno(dueno, base, "Ana", "Pérez", "LOSE150612MOCPNSA8", tercero);
        int lucia = alumno(dueno, base, "Lucía", "Martínez", "MARL160304MOCRPSA6", tercero);
        int juan = alumno(dueno, base, "Juan", "Pérez", "PEXJ200229HOCRXNA6", kinder);
        como(dueno).body(Map.of("nombre", "Rosa Martínez", "telefono", "9512223344", "parentesco", "MADRE", "paga", true))
                .when().post(base + "/alumnos/" + lucia + "/tutores").then().statusCode(200);

        // Materias: por nivel y grado, sin repetir; grado que no existe, no.
        int mate = como(dueno).body(Map.of("nivel", "PRIMARIA", "grado", 3, "nombre", "Matemáticas", "orden", 1, "activa", true))
                .when().post(ac + "/materias").then().statusCode(201).extract().path("id");
        int espanol = como(dueno).body(Map.of("nivel", "PRIMARIA", "grado", 3, "nombre", "Español", "orden", 2, "activa", true))
                .when().post(ac + "/materias").then().statusCode(201).extract().path("id");
        como(dueno).body(Map.of("nivel", "PRIMARIA", "grado", 3, "nombre", "Ciencias naturales", "orden", 3, "activa", true))
                .when().post(ac + "/materias").then().statusCode(201);
        como(dueno).body(Map.of("nivel", "PRIMARIA", "grado", 3, "nombre", " matemáticas ", "orden", 4, "activa", true))
                .when().post(ac + "/materias").then().statusCode(409);
        como(dueno).body(Map.of("nivel", "SECUNDARIA", "grado", 4, "nombre", "Física", "orden", 1, "activa", true))
                .when().post(ac + "/materias").then().statusCode(400);
        int lenguaje = como(dueno).body(Map.of("nivel", "PREESCOLAR", "grado", 2, "nombre", "Lenguaje y comunicación", "orden", 1, "activa", true))
                .when().post(ac + "/materias").then().statusCode(201).extract().path("id");
        como(dueno).queryParam("nivel", "PRIMARIA").queryParam("grado", 3).when().get(ac + "/materias").then().statusCode(200)
                .body("nombre", contains("Matemáticas", "Español", "Ciencias naturales"));

        // Trimestres: tres que cubren el ciclo; una segunda vez, no.
        como(dueno).when().post(ac + "/periodos/trimestres").then().statusCode(200).body("", hasSize(3))
                .body("[0].inicio", equalTo("2026-08-24")).body("[2].fin", equalTo("2027-07-15"))
                .body("[0].nombre", equalTo("1er trimestre"));
        como(dueno).when().post(ac + "/periodos/trimestres").then().statusCode(409);
        List<Integer> periodos = como(dueno).when().get(ac + "/periodos").then().statusCode(200).extract().path("id");
        int t1 = periodos.get(0);
        int t2 = periodos.get(1);

        // Captura: lista en orden de apellidos; escala 5 a 10; solo alumnos del grupo.
        como(dueno).queryParam("materia", mate).queryParam("periodo", t1).when().get(ac + "/grupos/" + tercero + "/calificaciones")
                .then().statusCode(200).body("numerica", equalTo(true))
                .body("alumnos.alumno", contains("Martínez Lucía", "Pérez Ana")).body("alumnos[0].valor", nullValue());
        como(dueno).body(Map.of("materiaId", mate, "periodoId", t1, "calificaciones", List.of(cal(ana, 11, null))))
                .when().put(ac + "/grupos/" + tercero + "/calificaciones").then().statusCode(400);
        como(dueno).body(Map.of("materiaId", mate, "periodoId", t1, "calificaciones", List.of(cal(juan, 9, null))))
                .when().put(ac + "/grupos/" + tercero + "/calificaciones").then().statusCode(400);
        como(dueno).body(Map.of("materiaId", lenguaje, "periodoId", t1, "calificaciones", List.of(cal(ana, 9, null))))
                .when().put(ac + "/grupos/" + tercero + "/calificaciones").then().statusCode(400).body(containsString("no es de"));
        como(dueno).body(Map.of("materiaId", mate, "periodoId", t1, "calificaciones", List.of(cal(ana, 9, null), cal(lucia, 5.5, "Repasar fracciones"))))
                .when().put(ac + "/grupos/" + tercero + "/calificaciones").then().statusCode(200)
                .body("alumnos[0].valor", num("5.5")).body("alumnos[1].valor", num("9"));
        como(dueno).body(Map.of("materiaId", mate, "periodoId", t2, "calificaciones", List.of(cal(ana, 8.5, null))))
                .when().put(ac + "/grupos/" + tercero + "/calificaciones").then().statusCode(200);
        como(dueno).body(Map.of("materiaId", espanol, "periodoId", t1, "calificaciones", List.of(cal(ana, 10, null))))
                .when().put(ac + "/grupos/" + tercero + "/calificaciones").then().statusCode(200);

        // Periodo cerrado: ya no se captura; reabierto, sí.
        como(dueno).body(Map.of("nombre", "1er trimestre", "orden", 1, "inicio", "2026-08-24", "fin", "2026-11-25", "cerrado", true))
                .when().put(ac + "/periodos/" + t1).then().statusCode(200).body("cerrado", equalTo(true));
        como(dueno).body(Map.of("materiaId", mate, "periodoId", t1, "calificaciones", List.of(cal(ana, 6, null))))
                .when().put(ac + "/grupos/" + tercero + "/calificaciones").then().statusCode(409);

        // Preescolar: solo observaciones.
        como(dueno).body(Map.of("materiaId", lenguaje, "periodoId", t2, "calificaciones", List.of(cal(juan, 9, null))))
                .when().put(ac + "/grupos/" + kinder + "/calificaciones").then().statusCode(400).body(containsString("preescolar"));
        como(dueno).body(Map.of("materiaId", lenguaje, "periodoId", t2, "calificaciones", List.of(cal(juan, null, "Reconoce las vocales"))))
                .when().put(ac + "/grupos/" + kinder + "/calificaciones").then().statusCode(200)
                .body("numerica", equalTo(false)).body("alumnos[0].observacion", equalTo("Reconoce las vocales"));

        // Pase de lista: no se pasa lista de mañana ni fuera del ciclo; vacío borra.
        como(dueno).body(Map.of("fecha", "2099-01-01", "registros", List.of())).when().put(ac + "/grupos/" + tercero + "/asistencia").then().statusCode(400);
        como(dueno).body(Map.of("fecha", "2026-08-01", "registros", List.of())).when().put(ac + "/grupos/" + tercero + "/asistencia").then().statusCode(400);
        como(dueno).body(Map.of("fecha", "2026-12-10", "registros", List.of(lista(ana, "presente", null), lista(lucia, "FALTA", "Sin aviso"))))
                .when().put(ac + "/grupos/" + tercero + "/asistencia").then().statusCode(200)
                .body("alumnos[0].estado", equalTo("FALTA")).body("alumnos[1].estado", equalTo("PRESENTE"));
        como(dueno).body(Map.of("fecha", "2026-12-11", "registros", List.of(lista(ana, "RETARDO", null), lista(lucia, "PRESENTE", null))))
                .when().put(ac + "/grupos/" + tercero + "/asistencia").then().statusCode(200);
        como(dueno).body(Map.of("fecha", "2026-12-11", "registros", List.of(lista(lucia, null, null))))
                .when().put(ac + "/grupos/" + tercero + "/asistencia").then().statusCode(200).body("alumnos[0].estado", nullValue());
        como(dueno).queryParam("fecha", "2026-12-10").when().get(ac + "/grupos/" + tercero + "/asistencia").then().statusCode(200)
                .body("alumnos[0].nota", equalTo("Sin aviso"));

        // Faltas del día, con la tutora que paga.
        como(dueno).queryParam("fecha", "2026-12-10").when().get(ac + "/faltas").then().statusCode(200)
                .body("", hasSize(1)).body("[0].alumno", equalTo("Lucía Martínez")).body("[0].tutor", equalTo("Rosa Martínez"))
                .body("[0].grupo", equalTo("Primaria 3.º A"));

        // Boleta de Ana: Matemáticas 9 y 8.5 → 8.7; Español 10; Ciencias sin capturar; general (8.7 + 10) / 2 = 9.3.
        como(dueno).when().get(ac + "/alumnos/" + ana + "/boleta").then().statusCode(200)
                .body("rvoe", equalTo("PRI-9")).body("grupo", equalTo("Primaria 3.º A"))
                .body("periodos", contains("1er trimestre", "2.º trimestre", "3er trimestre"))
                .body("materias[0].materia", equalTo("Matemáticas")).body("materias[0].promedio", num("8.7"))
                .body("materias[1].promedio", num("10")).body("materias[2].promedio", nullValue())
                .body("promedioGeneral", num("9.3"))
                .body("asistencia.asistencias", equalTo(1)).body("asistencia.retardos", equalTo(1));
        como(dueno).when().get(ac + "/alumnos/" + juan + "/boleta").then().statusCode(200).body("numerica", equalTo(false))
                .body("materias[0].observaciones[1]", equalTo("Reconoce las vocales"));
    }
}
