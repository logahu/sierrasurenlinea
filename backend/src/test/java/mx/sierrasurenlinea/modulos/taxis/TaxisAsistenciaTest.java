package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;

/** Pase de lista, hora de comida, permisos con reactivación y foto del chofer. */
@QuarkusTest
class TaxisAsistenciaTest {

    private static final String BASE = "/api/admin/negocios/sitio-azteca/taxis";

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    private static String entrar(String telefono, String contrasena) {
        return given().contentType(ContentType.JSON).body(Map.of("correo", telefono, "contrasena", contrasena))
                .when().post("/api/auth/entrar").then().statusCode(200).extract().path("token");
    }

    private static Map<String, Object> mov(String tipo, String motivo) {
        Map<String, Object> m = new HashMap<>();
        m.put("tipo", tipo);
        m.put("motivo", motivo);
        return m;
    }

    @Test
    void pasaListaComidaPermisoYRegreso() {
        String dueno = Sesiones.dueno();
        String telBase = Clientes.telefonoNuevo();
        como(dueno).body(Map.of("nombre", "Base lista", "telefono", telBase, "contrasena", "clave-segura-9",
                        "negocioSlug", "sitio-azteca", "rol", "BASE"))
                .when().post("/api/admin/usuarios").then().statusCode(201);
        String base = entrar(telBase, "clave-segura-9");

        // Ana es titular de una unidad; Beto no tiene unidad.
        String telAna = Clientes.telefonoNuevo();
        Map<?, ?> alta = como(base).body(Map.of("nombre", "Ana Lista", "telefono", telAna)).when()
                .post(BASE + "/choferes").then().statusCode(201).extract().as(Map.class);
        int ana = ((Number) ((Map<?, ?>) alta.get("chofer")).get("id")).intValue();
        String tokenAna = entrar(telAna, (String) alta.get("contrasena"));
        int beto = como(base).body(Map.of("nombre", "Beto Lista", "telefono", Clientes.telefonoNuevo())).when()
                .post(BASE + "/choferes").then().statusCode(201).extract().path("chofer.id");
        String numero = "L" + telAna.substring(telAna.length() - 6);
        Map<String, Object> unidad = new HashMap<>(Map.of("numero", numero, "titularId", ana, "activa", true));
        int u = como(base).body(unidad).when().post(BASE + "/unidades").then().statusCode(201).extract().path("id");
        String fila = "find { it.unidad?.id == " + u + " }";

        // Sin pase de lista: titular sugerido, la base puede pasarle lista o marcar falta.
        como(base).when().get(BASE + "/lista").then().statusCode(200)
                .body(fila + ".chofer.nombre", equalTo("Ana Lista"))
                .body(fila + ".confirmado", equalTo(false))
                .body(fila + ".dia.estado", equalTo("SIN_LISTA"))
                .body(fila + ".acciones", contains("LLEGADA", "FALTA"));
        // Ana no puede salir a comer sin que le pasen lista, ni pasarse lista ella.
        como(tokenAna).body(mov("COMIDA", null)).when().post("/api/chofer/estado").then().statusCode(409);
        como(tokenAna).body(mov("LLEGADA", null)).when().post("/api/chofer/estado").then().statusCode(409);

        // Pase de lista: queda confirmada como chofer del día de su unidad.
        como(base).body(mov("LLEGADA", null)).when().post(BASE + "/lista/" + ana).then().statusCode(200)
                .body(fila + ".confirmado", equalTo(true))
                .body(fila + ".dia.estado", equalTo("EN_SERVICIO"))
                .body(fila + ".acciones", contains("OCUPADO", "COMIDA", "PERMISO", "SALIDA"));
        // A Beto no se le pasa lista sin unidad.
        como(base).body(mov("LLEGADA", null)).when().post(BASE + "/lista/" + beto).then().statusCode(409);

        // Hora de comida: una al día, con hora de regreso.
        como(tokenAna).body(mov("COMIDA", null)).when().post("/api/chofer/estado").then().statusCode(200)
                .body("unidad.numero", equalTo(numero))
                .body("dia.estado", equalTo("COMIDA")).body("dia.comidaVence", notNullValue())
                .body("acciones", contains("REGRESO")).body("minutosComida", equalTo(60));
        como(tokenAna).body(mov("PERMISO", "Banco")).when().post("/api/chofer/estado").then().statusCode(409);
        como(tokenAna).body(mov("REGRESO", null)).when().post("/api/chofer/estado").then().statusCode(200)
                .body("dia.estado", equalTo("EN_SERVICIO")).body("dia.comidaUsada", equalTo(true))
                .body("acciones", not(hasItem("COMIDA")));
        como(tokenAna).body(mov("COMIDA", null)).when().post("/api/chofer/estado").then().statusCode(409);

        // Permiso: con motivo; la base puede reactivarla.
        como(tokenAna).body(mov("PERMISO", " ")).when().post("/api/chofer/estado").then().statusCode(400);
        como(tokenAna).body(mov("PERMISO", "Llevar a mi hijo al doctor")).when().post("/api/chofer/estado")
                .then().statusCode(200).body("dia.estado", equalTo("PERMISO"))
                .body("dia.motivo", equalTo("Llevar a mi hijo al doctor"));
        como(base).body(mov("REGRESO", null)).when().post(BASE + "/lista/" + ana).then().statusCode(200)
                .body(fila + ".dia.estado", equalTo("EN_SERVICIO"));

        // Fin de turno.
        como(tokenAna).body(mov("SALIDA", null)).when().post("/api/chofer/estado").then().statusCode(200)
                .body("dia.estado", equalTo("TERMINO")).body("acciones", empty())
                .body("dia.movimientos.tipo", contains("LLEGADA", "COMIDA", "REGRESO", "PERMISO", "REGRESO", "SALIDA"));

        // Falta de Beto (sin unidad): aparece al final de la lista.
        como(base).body(mov("FALTA", null)).when().post(BASE + "/lista/" + beto).then().statusCode(200)
                .body("find { it.chofer.id == " + beto + " }.dia.estado", equalTo("FALTA"));
        como(base).body(mov("BAILAR", null)).when().post(BASE + "/lista/" + beto).then().statusCode(409);

        // Todo queda en el historial.
        List<String> acciones = como(dueno).when().get("/api/admin/historial?entidad=ASISTENCIA").then()
                .statusCode(200).extract().path("renglones.accion");
        org.hamcrest.MatcherAssert.assertThat(acciones, hasItem(containsString("Pasó lista a Ana Lista")));
        org.hamcrest.MatcherAssert.assertThat(acciones, hasItem("Ana Lista salió a comer"));
        org.hamcrest.MatcherAssert.assertThat(acciones, hasItem("Marcó falta a Beto Lista"));
    }

    @Test
    void laBaseLePoneFotoAlChofer() {
        String dueno = Sesiones.dueno();
        int id = como(dueno).body(Map.of("nombre", "Carlos Foto", "telefono", Clientes.telefonoNuevo())).when()
                .post(BASE + "/choferes").then().statusCode(201).extract().path("chofer.id");
        // Un dibujo del sitio sí; una imagen de otro lado no.
        como(dueno).body(Map.of("avatar", "avatar:sol")).when().put(BASE + "/choferes/" + id + "/foto")
                .then().statusCode(200).body("avatar", equalTo("avatar:sol"));
        como(dueno).body(Map.of("avatar", "https://otro.sitio/foto.jpg")).when().put(BASE + "/choferes/" + id + "/foto")
                .then().statusCode(400);
        como(dueno).when().get(BASE + "/choferes").then().statusCode(200)
                .body("find { it.id == " + id + " }.avatar", equalTo("avatar:sol"));
        como(dueno).when().get("/api/admin/historial?entidad=CHOFER").then().statusCode(200)
                .body("renglones.accion", hasItem("Cambió la foto de Carlos Foto"));
    }
}
