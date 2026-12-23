package mx.sierrasurenlinea.modulos.agenda;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** El encargado captura la cita de quien llama o llega al local. */
@QuarkusTest
class NuevaCitaTest {

    private static final String SLUG = "estudio-melgarejo";
    private static final String EQUIPO = "/api/admin/negocios/" + SLUG + "/equipo";
    private static final String NUEVA = "/api/admin/nueva-cita/" + SLUG;
    /** Un lunes que no usan las otras pruebas de agenda (comparten la base). */
    private static final String DIA = "2027-02-08";

    private String dueno;
    private String telAna;
    private int ana;

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    @BeforeEach
    void preparar() {
        RelojAgenda.fijar(LocalDateTime.of(2027, 2, 8, 9, 30));
        dueno = Sesiones.dueno();
        telAna = Clientes.telefonoNuevo();
        ana = como(dueno).body(Map.of("nombre", "Ana Nueva Cita", "telefono", telAna, "contrasena", "clave-empleado-1"))
                .when().post(EQUIPO).then().statusCode(201).extract().path("id");
    }

    @AfterEach
    void limpiar() {
        RelojAgenda.real();
        como(dueno).body(Map.of("nombre", "x", "activo", false)).when().put(EQUIPO + "/" + ana).then().statusCode(200);
    }

    private List<Integer> servicios() {
        return como(dueno).when().get(NUEVA + "/servicios").then().statusCode(200).extract().jsonPath().getList("id");
    }

    private Map<String, Object> cita(List<Integer> servicios, String hora, String telefono) {
        Map<String, Object> c = new HashMap<>();
        c.put("servicios", servicios);
        c.put("fecha", DIA);
        c.put("hora", hora);
        c.put("empleadoId", ana);
        c.put("nombre", "  Rosa Martínez ");
        c.put("telefono", telefono);
        c.put("notas", "Llamó por teléfono");
        return c;
    }

    private List<String> horas(List<Integer> servicios) {
        return como(dueno).queryParam("servicios", servicios.toArray()).queryParam("fecha", DIA).queryParam("empleado", ana)
                .when().get(NUEVA + "/horarios").then().statusCode(200).extract().jsonPath().getList("horarios.hora");
    }

    @Test
    void quedaConfirmadaOcupaLaHoraYNoCreaCuenta() {
        List<Integer> dos = servicios().subList(0, 2);
        String tel = Clientes.telefonoNuevo();
        assertTrue(horas(dos).contains("10:00"));

        JsonPath r = como(dueno).body(cita(dos, "10:00", tel)).when().post(NUEVA).then().statusCode(201)
                .body("estado", equalTo("ACEPTADO")).body("clienteNombre", equalTo("Rosa Martínez"))
                .body("empleadoId", equalTo(ana)).body("servicios", hasSize(2)).extract().jsonPath();

        // Dos servicios de una hora: ya no se puede empezar a las 10 ni a las 11.
        List<String> libres = horas(dos.subList(0, 1));
        assertFalse(libres.contains("10:00") || libres.contains("11:00"));
        assertTrue(libres.contains("12:00"));

        como(dueno).when().get("/api/admin/agenda?negocio=" + SLUG + "&desde=" + DIA).then().statusCode(200)
                .body("citas.find { it.pedidoId == " + r.getInt("pedidoId") + " }.notas", equalTo("Llamó por teléfono"));
        QuarkusTransaction.requiringNew().run(() -> {
            Pedido p = Pedido.findById(r.getLong("pedidoId"));
            assertNull(p.cliente);
            assertEquals(Pedido.PANEL, p.origen);
            assertTrue(p.prueba, "el negocio está en pruebas");
            assertTrue(Cliente.porTelefono(tel).isEmpty(), "no se le crea cuenta");
        });

        // La misma hora otra vez: 409. Al cancelarla, vuelve a quedar libre.
        como(dueno).body(cita(dos, "10:00", tel)).when().post(NUEVA).then().statusCode(409);
        como(dueno).body(Map.of("estado", "CANCELADO")).when().put("/api/admin/pedidos/" + r.getInt("pedidoId") + "/estado")
                .then().statusCode(200);
        assertTrue(horas(dos).contains("10:00"));
    }

    @Test
    void revisaLosDatos() {
        List<Integer> uno = servicios().subList(0, 1);
        como(dueno).body(cita(uno, "12:00", "123")).when().post(NUEVA).then().statusCode(400)
                .body(containsString("10 dígitos"));
        como(dueno).body(cita(List.of(), "12:00", Clientes.telefonoNuevo())).when().post(NUEVA).then().statusCode(400);
        // Ya pasó y fuera del horario.
        como(dueno).body(cita(uno, "09:00", Clientes.telefonoNuevo())).when().post(NUEVA).then().statusCode(409);
        como(dueno).body(cita(uno, "23:00", Clientes.telefonoNuevo())).when().post(NUEVA).then().statusCode(409);
        como(dueno).queryParam("servicios", uno.get(0)).queryParam("fecha", "2027-02-01")
                .when().get(NUEVA + "/horarios").then().statusCode(400);
    }

    @Test
    void soloElEncargadoDeEseNegocio() {
        String empleado = Sesiones.entrar(telAna, "clave-empleado-1");
        como(empleado).when().get(NUEVA + "/servicios").then().statusCode(403);
        given().contentType(ContentType.JSON).when().get(NUEVA + "/servicios").then().statusCode(401);
        // Un negocio sin agenda no tiene citas que capturar.
        como(dueno).when().get("/api/admin/nueva-cita/turamohoy/servicios").then().statusCode(404);
    }
}
