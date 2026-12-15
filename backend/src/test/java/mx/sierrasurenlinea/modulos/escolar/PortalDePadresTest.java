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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

/**
 * Portal de padres y circulares de punta a punta: la escuela invita al tutor con un código, el tutor
 * lo usa desde su cuenta del sitio (con el mismo teléfono), ve a sus hijos y lee las circulares;
 * la escuela ve quién las leyó. Un maestro solo publica a sus grupos.
 */
@QuarkusTest
class PortalDePadresTest {

    private static final String CONTRASENA = "clave-de-prueba-123";
    private static final String CLAVE_CLIENTE = "clave-cliente-1";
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
                            "delete from escolar_circular_lectura where circular_id in (select id from escolar_circular where negocio_id = ?1)",
                            "delete from escolar_circular where negocio_id = ?1",
                            "delete from escolar_asignacion where negocio_id = ?1",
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

    private static int alumno(String token, String base, String nombre, String paterno, String curp, int grupo) {
        int id = como(token).body(Map.of("nombre", nombre, "apellidoPaterno", paterno, "curp", curp))
                .when().post(base + "/alumnos").then().statusCode(201).extract().path("id");
        como(token).body(Map.of("grupoId", grupo)).when().post(base + "/alumnos/" + id + "/inscripcion").then().statusCode(200);
        return id;
    }

    /** Agrega el tutor y devuelve su id. */
    private static int tutor(String token, String base, int alumno, String nombre, String tel, String parentesco) {
        return como(token).body(Map.of("nombre", nombre, "telefono", tel, "parentesco", parentesco, "paga", false))
                .when().post(base + "/alumnos/" + alumno + "/tutores").then().statusCode(200)
                .extract().path("tutores.find { it.nombre == '" + nombre + "' }.id");
    }

    private static Map<String, Object> circular(String titulo, String alcance, String clave, Object valor) {
        Map<String, Object> m = new HashMap<>(Map.of("titulo", titulo, "cuerpo", "Texto de " + titulo, "alcance", alcance));
        if (clave != null) {
            m.put(clave, valor);
        }
        return m;
    }

    @Test
    void elTutorEntraConSuCodigoYLeeLasCirculares() {
        String dueno = Sesiones.dueno();
        String slug = escuela(dueno, "Colegio portal de prueba");
        String base = "/api/admin/negocios/" + slug + "/escolar";
        como(dueno).body(Map.of("activo", true, "rvoe", "PRI-1")).when().put(base + "/niveles/PRIMARIA").then().statusCode(200);
        int ciclo = como(dueno).body(Map.of("nombre", "2026-2027", "inicio", "2026-08-24", "fin", "2027-07-15", "actual", true))
                .when().post(base + "/ciclos").then().statusCode(201).extract().path("id");
        int tercero = como(dueno).body(Map.of("cicloId", ciclo, "nivel", "PRIMARIA", "grado", 3, "nombre", "A"))
                .when().post(base + "/grupos").then().statusCode(201).extract().path("id");
        int cuarto = como(dueno).body(Map.of("cicloId", ciclo, "nivel", "PRIMARIA", "grado", 4, "nombre", "A"))
                .when().post(base + "/grupos").then().statusCode(201).extract().path("id");
        int ana = alumno(dueno, base, "Ana", "Pérez", "LOSE150612MOCPNSA8", tercero);
        int luis = alumno(dueno, base, "Luis", "Pérez", "MARL160304MOCRPSA6", cuarto);
        int pedro = alumno(dueno, base, "Pedro", "Ruiz", "GOMP150101HOCMRDA2", cuarto);

        String telMaria = Clientes.telefonoNuevo();
        int maria = tutor(dueno, base, ana, "María López", telMaria, "MADRE");
        assert tutor(dueno, base, luis, "María López", telMaria, "MADRE") == maria;
        tutor(dueno, base, ana, "José Pérez", telefono(), "PADRE");
        tutor(dueno, base, pedro, "Rosa Ruiz", telefono(), "MADRE");
        int uniforme = como(dueno).body(Map.of("nombre", "Uniforme", "tipo", "OTRO", "monto", 350, "activo", true))
                .when().post(base + "/cobranza/conceptos").then().statusCode(201).extract().path("id");
        como(dueno).body(Map.of("conceptoId", uniforme)).when().post(base + "/cobranza/alumnos/" + ana + "/cargos").then().statusCode(200);

        // La escuela invita a María: el código solo se ve una vez y queda «invitado».
        String codigo = como(dueno).when().post(base + "/tutores/" + maria + "/invitacion").then().statusCode(200)
                .body("codigo", matchesPattern("[A-Z2-9]{4}-[A-Z2-9]{4}"))
                .body("mensaje", containsString("Colegio portal de prueba"))
                .body("enlace", containsString("/cuenta/escuela?codigo="))
                .extract().path("codigo");
        como(dueno).when().get(base + "/alumnos/" + ana).then().statusCode(200)
                .body("tutores.find { it.id == " + maria + " }.portal", equalTo("INVITADO"))
                .body("tutores.find { it.parentesco == 'PADRE' }.portal", nullValue());

        // Con otra cuenta (otro teléfono) el código no sirve; un código inventado tampoco.
        String extrana = Clientes.nuevo("Persona Extraña");
        como(extrana).body(Map.of("codigo", codigo)).when().post("/api/clientes/yo/escuela/vincular").then().statusCode(409)
                .body("mensaje", containsString("termina en " + telMaria.substring(6)));
        String mama = Clientes.registrar("María López", telMaria, CLAVE_CLIENTE);
        como(mama).body(Map.of("codigo", "ZZZZ-ZZZZ")).when().post("/api/clientes/yo/escuela/vincular").then().statusCode(400);
        como(mama).when().get("/api/clientes/yo/escuela").then().statusCode(200).body("hijos", hasSize(0));

        // Con su teléfono y el código (en minúsculas y sin guion) queda ligada a sus dos hijos.
        como(mama).body(Map.of("codigo", codigo.toLowerCase().replace("-", " "))).when()
                .post("/api/clientes/yo/escuela/vincular").then().statusCode(200)
                .body("hijos.nombre", containsInAnyOrder("Ana Pérez", "Luis Pérez"))
                .body("hijos.find { it.nombre == 'Ana Pérez' }.grupo", equalTo("Primaria 3.º A"));
        como(extrana).body(Map.of("codigo", codigo)).when().post("/api/clientes/yo/escuela/vincular").then().statusCode(400);
        como(dueno).when().get(base + "/alumnos/" + luis).then()
                .body("tutores.find { it.id == " + maria + " }.portal", equalTo("LIGADO"));

        // Circulares: a la escuela, al grupo de Ana, a Luis, y a un nivel sin hijos de María.
        int general = como(dueno).body(circular("Suspensión de clases", "ESCUELA", null, null)).when()
                .post(base + "/circulares").then().statusCode(201).body("destino", equalTo("Toda la escuela"))
                .body("familias", equalTo(3)).body("conAcceso", equalTo(1)).body("leidas", equalTo(0)).extract().path("id");
        como(dueno).body(circular("Tarea de 3.º", "GRUPO", "grupoId", tercero)).when().post(base + "/circulares").then().statusCode(201)
                .body("destino", equalTo("Primaria 3.º A")).body("familias", equalTo(2));
        como(dueno).body(circular("Cita con la maestra", "ALUMNO", "alumnoId", luis)).when().post(base + "/circulares").then().statusCode(201)
                .body("familias", equalTo(1));
        como(dueno).body(circular("Junta de secundaria", "NIVEL", "nivel", "SECUNDARIA")).when().post(base + "/circulares").then()
                .statusCode(201).body("familias", equalTo(0));
        como(dueno).body(circular("Sin destino", "GRUPO", null, null)).when().post(base + "/circulares").then().statusCode(400);
        como(dueno).body(circular("Rara", "PLANETA", null, null)).when().post(base + "/circulares").then().statusCode(400);

        como(mama).when().get("/api/clientes/yo/escuela").then().statusCode(200)
                .body("avisos.titulo", containsInAnyOrder("Suspensión de clases", "Tarea de 3.º", "Cita con la maestra"))
                .body("avisos.find { it.titulo == 'Suspensión de clases' }.alumnos", containsInAnyOrder("Ana Pérez", "Luis Pérez"))
                .body("hijos.find { it.nombre == 'Ana Pérez' }.avisosSinLeer", equalTo(2))
                .body("hijos.find { it.nombre == 'Luis Pérez' }.avisosSinLeer", equalTo(2));

        // El detalle de Ana: boleta del ciclo, su cuenta y sus avisos. Pedro no es su hijo.
        como(mama).when().get("/api/clientes/yo/escuela/hijos/" + ana).then().statusCode(200)
                .body("boleta.grupo", equalTo("Primaria 3.º A")).body("boleta.ciclo", equalTo("2026-2027"))
                .body("cuenta.cargos", hasSize(1)).body("avisos", hasSize(2));
        como(mama).when().get("/api/clientes/yo/escuela/hijos/" + luis).then().statusCode(200).body("cuenta", nullValue());
        como(mama).when().get("/api/clientes/yo/escuela/hijos/" + pedro).then().statusCode(404);
        como(extrana).when().get("/api/clientes/yo/escuela/hijos/" + ana).then().statusCode(404);

        // Acuse: María lee la general; la escuela ve quién falta y si tiene acceso.
        como(mama).when().post("/api/clientes/yo/escuela/avisos/" + general + "/leido").then().statusCode(204);
        como(mama).when().post("/api/clientes/yo/escuela/avisos/" + general + "/leido").then().statusCode(204);
        como(extrana).when().post("/api/clientes/yo/escuela/avisos/" + general + "/leido").then().statusCode(404);
        como(dueno).when().get(base + "/circulares/" + general).then().statusCode(200)
                .body("circular.leidas", equalTo(1))
                .body("lecturas", hasSize(3))
                .body("lecturas.find { it.tutor == 'María López' }.leida", notNullValue())
                .body("lecturas.find { it.tutor == 'María López' }.alumnos", containsString("Luis Pérez"))
                .body("lecturas.find { it.tutor == 'José Pérez' }.conAcceso", equalTo(false))
                .body("lecturas[0].leida", nullValue());
        como(mama).when().get("/api/clientes/yo/escuela").then()
                .body("hijos.find { it.nombre == 'Ana Pérez' }.avisosSinLeer", equalTo(1));

        // Retirada, ya no la ven los padres.
        como(dueno).when().post(base + "/circulares/" + general + "/retirar").then().statusCode(200).body("retirada", notNullValue());
        como(mama).when().get("/api/clientes/yo/escuela").then()
                .body("avisos.titulo", not(hasItem("Suspensión de clases")));
        como(dueno).when().get(base + "/circulares").then().statusCode(200).body("", hasSize(4));

        // Un maestro solo manda a sus grupos y solo ve lo suyo; no invita a nadie.
        String telMaestro = telefono();
        int maestro = como(dueno).body(Map.of("nombre", "Profa. Rosa", "telefono", telMaestro, "rol", "MAESTRO", "contrasena", CONTRASENA))
                .when().post(base + "/personal").then().statusCode(201).extract().path("id");
        como(dueno).body(Map.of("grupoId", tercero)).when().post(base + "/personal/" + maestro + "/asignaciones").then().statusCode(200);
        String profa = Sesiones.entrar(telMaestro, CONTRASENA);
        como(profa).body(circular("Traer cartulina", "GRUPO", "grupoId", tercero)).when().post(base + "/circulares").then().statusCode(201);
        como(profa).body(circular("A 4.º", "GRUPO", "grupoId", cuarto)).when().post(base + "/circulares").then().statusCode(403);
        como(profa).body(circular("A todos", "ESCUELA", null, null)).when().post(base + "/circulares").then().statusCode(403);
        como(profa).when().get(base + "/circulares").then().statusCode(200).body("", hasSize(1));
        como(profa).when().get(base + "/circulares/" + general).then().statusCode(403);
        como(profa).when().post(base + "/tutores/" + maria + "/invitacion").then().statusCode(403);

        // «Mis datos» incluye la escuela; si la escuela le quita el acceso, ya no ve nada.
        como(mama).when().get("/api/clientes/yo/datos").then().statusCode(200)
                .body(containsString("Colegio portal de prueba"));
        como(dueno).when().delete(base + "/tutores/" + maria + "/acceso").then().statusCode(204);
        como(mama).when().get("/api/clientes/yo/escuela").then().body("hijos", hasSize(0)).body("avisos", hasSize(0));
        como(mama).when().get("/api/clientes/yo/escuela/hijos/" + ana).then().statusCode(404);

        // Al borrar su cuenta, el tutor sigue en la escuela pero sin acceso.
        String otro = como(dueno).when().post(base + "/tutores/" + maria + "/invitacion").then().extract().path("codigo");
        como(mama).body(Map.of("codigo", otro)).when().post("/api/clientes/yo/escuela/vincular").then().statusCode(200);
        como(mama).body(Map.of("contrasena", CLAVE_CLIENTE)).when().post("/api/clientes/yo/baja").then().statusCode(204);
        como(dueno).when().get(base + "/alumnos/" + ana).then()
                .body("tutores.find { it.id == " + maria + " }.portal", nullValue())
                .body("tutores.find { it.id == " + maria + " }.nombre", equalTo("María López"));
    }
}
