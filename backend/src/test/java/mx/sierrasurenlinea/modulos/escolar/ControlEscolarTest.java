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

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;

/** Control escolar de punta a punta: una escuela nueva con niveles, ciclo, grupos, alumnos y tutores. */
@QuarkusTest
class ControlEscolarTest {

    private static final String CURP_ANA = "LOSE150612MOCPNSA8";
    private static final String CURP_JUAN = "PEXJ200229HOCRXNA6";

    private final List<String> creadas = new ArrayList<>();

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    /** Una escuela nueva, dada de alta como cualquier negocio, con o sin el módulo escolar. */
    private String escuela(String dueno, String nombre, boolean conModulo) {
        Map<String, Object> m = new HashMap<>(Map.of("nombre", nombre, "giro", "servicios", "whatsapp", "9511234567"));
        m.put("modulos", conModulo ? List.of("escolar") : List.of());
        String slug = como(dueno).body(m).when().post("/api/admin/negocios").then().statusCode(201).extract().path("slug");
        creadas.add(slug);
        return "/api/admin/negocios/" + slug + "/escolar";
    }

    @AfterEach
    void borrarLasCreadas() {
        QuarkusTransaction.requiringNew().run(() -> {
            var em = Negocio.getEntityManager();
            for (String slug : creadas) {
                Negocio.porSlug(slug).ifPresent(n -> {
                    for (String sql : List.of(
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

    private static Map<String, Object> alumno(String nombre, String paterno, String curp) {
        Map<String, Object> m = new HashMap<>();
        m.put("nombre", nombre);
        m.put("apellidoPaterno", paterno);
        m.put("apellidoMaterno", "López");
        m.put("curp", curp);
        return m;
    }

    private static Map<String, Object> tutor(String nombre, String telefono, String parentesco, boolean paga) {
        Map<String, Object> m = new HashMap<>();
        m.put("nombre", nombre);
        m.put("telefono", telefono);
        m.put("parentesco", parentesco);
        m.put("paga", paga);
        return m;
    }

    @Test
    void importaAlumnosDesdeUnCsvTodoONada() {
        String dueno = Sesiones.dueno();
        String base = escuela(dueno, "Colegio Importado de prueba", true);
        como(dueno).body(Map.of("activo", true, "rvoe", "PRI-1")).when().put(base + "/niveles/PRIMARIA").then().statusCode(200);
        int ciclo = como(dueno).body(Map.of("nombre", "2026-2027", "inicio", "2026-08-24", "fin", "2027-07-15", "actual", true))
                .when().post(base + "/ciclos").then().statusCode(201).extract().path("id");
        como(dueno).body(Map.of("cicloId", ciclo, "nivel", "PRIMARIA", "grado", 1, "nombre", "A", "cupo", 2))
                .when().post(base + "/grupos").then().statusCode(201);

        // Excel en español: punto y coma. Renglón 3: CURP mala; renglón 4: grupo que no existe;
        // renglón 5: repite la CURP del 2; renglón 6: llena el cupo de 1.º A (ya van 2).
        String conErrores = "Nombre;Apellido paterno;Apellido materno;CURP;Nivel;Grado;Grupo;Tutor nombre;Tutor teléfono;Parentesco\n"
                + "Lucía;Martínez;Ruiz;MARL160304MOCRPSA6;Primaria;1;A;Rosa Ruiz;951 222 3344;madre\n"
                + "Carlos;Ruiz;;RUGC170915HOCZRRA4;Primaria;1;A;;;\n"
                + "Daniela;Sánchez;;SATD180101MDFNRNA2;Primaria;2;B;;;\n"
                + "Otra;Martínez;;MARL160304MOCRPSA6;;;;;;\n"
                + "Juan;Pérez;López;PEXJ200229HOCRXNA6;Primaria;1;A;Rosa Ruiz;9512223344;TUTOR\n"
                + "Ana;Pérez;López;LOSE150612MOCPNSA8;Primaria;1;a;;;\n";
        como(dueno).contentType("text/csv; charset=UTF-8").body(conErrores).queryParam("confirmar", true)
                .when().post(base + "/alumnos/importar").then().statusCode(200)
                .body("aplicado", equalTo(false)).body("renglones", equalTo(6))
                .body("errores.renglon", org.hamcrest.Matchers.contains(3, 4, 5, 7));
        como(dueno).when().get(base + "/alumnos").then().statusCode(200).body("", hasSize(0));

        // Sin confirmar, «solo correctos» tampoco guarda; un archivo sin nada bueno no se aplica.
        como(dueno).contentType("text/csv; charset=UTF-8").body(conErrores).queryParam("soloCorrectos", true)
                .when().post(base + "/alumnos/importar").then().statusCode(200).body("aplicado", equalTo(false)).body("nuevos", equalTo(2));
        como(dueno).contentType("text/csv; charset=UTF-8").body("nombre;apellido_paterno;curp\nCarlos;Ruiz;MAL\n")
                .queryParam("confirmar", true).queryParam("soloCorrectos", true)
                .when().post(base + "/alumnos/importar").then().statusCode(200).body("aplicado", equalTo(false)).body("errores", hasSize(1));
        como(dueno).when().get(base + "/alumnos").then().statusCode(200).body("", hasSize(0));

        // Corregido: se guarda todo; el tutor que se repite por teléfono es uno solo.
        String bien = "nombre,apellido_paterno,curp,nivel,grado,grupo,tutor_nombre,tutor_telefono,parentesco\n"
                + "Lucía,Martínez,MARL160304MOCRPSA6,PRIMARIA,1,A,Rosa Ruiz,951 222 3344,MADRE\n"
                + "Carlos,Ruiz,RUGC170915HOCZRRA5,,,,,,\n"
                + "Juan,Pérez,PEXJ200229HOCRXNA6,primaria,1º,a,Rosa Ruiz,9512223344,\n";
        como(dueno).contentType("text/csv; charset=UTF-8").body(bien).when().post(base + "/alumnos/importar").then().statusCode(200)
                .body("aplicado", equalTo(false)).body("nuevos", equalTo(3)).body("errores", hasSize(0));
        como(dueno).contentType("text/csv; charset=UTF-8").body(bien).queryParam("confirmar", true)
                .when().post(base + "/alumnos/importar").then().statusCode(200)
                .body("aplicado", equalTo(true)).body("nuevos", equalTo(3)).body("inscritos", equalTo(2))
                .body("conTutor", equalTo(2));
        como(dueno).when().get(base + "/grupos").then().body("[0].inscritos", equalTo(2));
        QuarkusTransaction.requiringNew().run(() -> org.junit.jupiter.api.Assertions.assertEquals(1L,
                Tutor.count("negocio.slug = ?1", creadas.get(0))));

        // Volver a subir el mismo archivo no duplica: los tres ya estaban.
        como(dueno).contentType("text/csv; charset=UTF-8").body(bien).queryParam("confirmar", true)
                .when().post(base + "/alumnos/importar").then().statusCode(200)
                .body("aplicado", equalTo(true)).body("nuevos", equalTo(0)).body("omitidos", equalTo(3));
    }

    @Test
    void importaSoloLosRenglonesCorrectosSiSePide() {
        String dueno = Sesiones.dueno();
        String base = escuela(dueno, "Colegio Importado en partes", true);
        String csv = "nombre,apellido_paterno,curp\nLucía,Martínez,MARL160304MOCRPSA6\nCarlos,Ruiz,RUGC170915HOCZRRA4\n";
        como(dueno).contentType("text/csv; charset=UTF-8").body(csv).queryParam("confirmar", true).queryParam("soloCorrectos", true)
                .when().post(base + "/alumnos/importar").then().statusCode(200)
                .body("aplicado", equalTo(true)).body("nuevos", equalTo(1)).body("errores.renglon", org.hamcrest.Matchers.contains(3));
        como(dueno).when().get(base + "/alumnos").then().statusCode(200).body("", hasSize(1));

        // Se corrige el que faltó y se sube el mismo archivo: el primero ya estaba.
        como(dueno).contentType("text/csv; charset=UTF-8").body(csv.replace("RRA4", "RRA5")).queryParam("confirmar", true)
                .when().post(base + "/alumnos/importar").then().statusCode(200)
                .body("aplicado", equalTo(true)).body("nuevos", equalTo(1)).body("omitidos", equalTo(1));
    }

    @Test
    void sinElModuloNoHayControlEscolar() {
        String dueno = Sesiones.dueno();
        String base = escuela(dueno, "Florería sin escuela", false);
        como(dueno).when().get(base + "/niveles").then().statusCode(404).body(containsString("no tiene control escolar"));
    }

    @Test
    void unaEscuelaDeLaInscripcionALosTutores() {
        String dueno = Sesiones.dueno();
        String base = escuela(dueno, "Colegio Benito Juárez de prueba", true);

        // Niveles: los cinco aparecen; primaria se activa con su RVOE.
        como(dueno).when().get(base + "/niveles").then().statusCode(200).body("", hasSize(5))
                .body("find { it.nivel == 'PRIMARIA' }.configurado", equalTo(false));
        como(dueno).body(Map.of("activo", true, "rvoe", " pri-123/2020 ", "cct", "20PPR0001X")).when()
                .put(base + "/niveles/primaria").then().statusCode(200)
                .body("rvoe", equalTo("PRI-123/2020")).body("activo", equalTo(true));

        // Ciclo: el primero queda como actual; fechas al revés no.
        como(dueno).body(Map.of("nombre", "2027-2028", "inicio", "2028-07-01", "fin", "2027-08-01", "actual", false))
                .when().post(base + "/ciclos").then().statusCode(400);
        int ciclo = como(dueno).body(Map.of("nombre", "2026-2027", "inicio", "2026-08-24", "fin", "2027-07-15", "actual", false))
                .when().post(base + "/ciclos").then().statusCode(201).body("actual", equalTo(true)).extract().path("id");

        // Grupos: solo de niveles activos y con grados que existen.
        como(dueno).body(Map.of("cicloId", ciclo, "nivel", "SECUNDARIA", "grado", 1, "nombre", "A"))
                .when().post(base + "/grupos").then().statusCode(409);
        como(dueno).body(Map.of("cicloId", ciclo, "nivel", "PRIMARIA", "grado", 7, "nombre", "A"))
                .when().post(base + "/grupos").then().statusCode(400);
        int tercero = como(dueno).body(Map.of("cicloId", ciclo, "nivel", "PRIMARIA", "grado", 3, "nombre", " a ", "cupo", 1))
                .when().post(base + "/grupos").then().statusCode(201)
                .body("etiqueta", equalTo("Primaria 3.º A")).extract().path("id");
        int terceroB = como(dueno).body(Map.of("cicloId", ciclo, "nivel", "PRIMARIA", "grado", 3, "nombre", "B"))
                .when().post(base + "/grupos").then().statusCode(201).extract().path("id");

        // Alumnos: la CURP se valida y no se repite; la fecha sale de la CURP.
        como(dueno).body(alumno("Ana", "Pérez", "LOSE150612MOCPNSA7")).when().post(base + "/alumnos").then().statusCode(400);
        int ana = como(dueno).body(alumno("Ana", "Pérez", CURP_ANA.toLowerCase())).when().post(base + "/alumnos")
                .then().statusCode(201).body("curp", equalTo(CURP_ANA)).body("fechaNacimiento", equalTo("2015-06-12"))
                .extract().path("id");
        como(dueno).body(alumno("Otra", "Pérez", CURP_ANA)).when().post(base + "/alumnos").then().statusCode(409);
        int juan = como(dueno).body(alumno("Juan", "Pérez", CURP_JUAN)).when().post(base + "/alumnos")
                .then().statusCode(201).extract().path("id");

        // Tutores: el primero paga aunque no se marque; un hermano comparte al tutor por teléfono.
        como(dueno).body(tutor("María López", "951 123 4567", "MADRE", false)).when()
                .post(base + "/alumnos/" + ana + "/tutores").then().statusCode(200)
                .body("tutores", hasSize(1)).body("tutores[0].paga", equalTo(true));
        como(dueno).body(tutor("José Pérez", "9517654321", "PADRE", true)).when()
                .post(base + "/alumnos/" + ana + "/tutores").then().statusCode(200)
                .body("tutores", hasSize(2)).body("tutores.find { it.parentesco == 'MADRE' }.paga", equalTo(false))
                .body("tutores.find { it.parentesco == 'PADRE' }.paga", equalTo(true));
        int jose = como(dueno).when().get(base + "/alumnos/" + ana).then().statusCode(200)
                .extract().path("tutores.find { it.parentesco == 'PADRE' }.id");
        como(dueno).when().delete(base + "/alumnos/" + ana + "/tutores/" + jose).then().statusCode(409);
        como(dueno).body(tutor("María López", "9511234567", "MADRE", false)).when()
                .post(base + "/alumnos/" + juan + "/tutores").then().statusCode(200);
        QuarkusTransaction.requiringNew().run(() -> org.junit.jupiter.api.Assertions.assertEquals(2L,
                Tutor.count("negocio.slug = ?1", creadas.get(0))));

        // Inscripción: cupo, cambio de grupo y lista del grupo.
        como(dueno).body(Map.of("grupoId", tercero)).when().post(base + "/alumnos/" + ana + "/inscripcion")
                .then().statusCode(200).body("inscripciones", hasSize(1));
        como(dueno).body(Map.of("grupoId", tercero)).when().post(base + "/alumnos/" + juan + "/inscripcion")
                .then().statusCode(409).body(containsString("lleno"));
        como(dueno).body(Map.of("grupoId", terceroB)).when().post(base + "/alumnos/" + ana + "/inscripcion")
                .then().statusCode(200).body("inscripciones", hasSize(1))
                .body("inscripciones[0].grupo", equalTo("Primaria 3.º B"));
        como(dueno).body(Map.of("grupoId", tercero)).when().post(base + "/alumnos/" + juan + "/inscripcion")
                .then().statusCode(200);
        como(dueno).when().get(base + "/grupos").then().statusCode(200).body("", hasSize(2))
                .body("find { it.nombre == 'A' }.inscritos", equalTo(1));
        como(dueno).queryParam("grupo", tercero).when().get(base + "/alumnos").then().statusCode(200)
                .body("", hasSize(1)).body("[0].nombreCompleto", equalTo("Juan Pérez López"));
        como(dueno).queryParam("q", "ana p").when().get(base + "/alumnos").then().statusCode(200)
                .body("", hasSize(1)).body("[0].grupo", equalTo("Primaria 3.º B"));

        // Baja: deja el lugar libre y no se puede inscribir hasta reactivarlo.
        como(dueno).when().post(base + "/alumnos/" + juan + "/baja").then().statusCode(200)
                .body("estado", equalTo("BAJA")).body("inscripciones[0].estado", equalTo("BAJA"));
        como(dueno).queryParam("q", "juan").when().get(base + "/alumnos").then().statusCode(200)
                .body("[0].grupo", nullValue());
        como(dueno).body(Map.of("grupoId", tercero)).when().post(base + "/alumnos/" + juan + "/inscripcion")
                .then().statusCode(409);
        como(dueno).when().post(base + "/alumnos/" + juan + "/reactivar").then().statusCode(200).body("estado", equalTo("ACTIVO"));
        como(dueno).body(Map.of("grupoId", tercero)).when().post(base + "/alumnos/" + juan + "/inscripcion")
                .then().statusCode(200).body("inscripciones[0].estado", equalTo("INSCRITO"));
    }
}
