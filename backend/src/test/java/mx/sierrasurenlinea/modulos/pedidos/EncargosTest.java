package mx.sierrasurenlinea.modulos.pedidos;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Seguimiento del encargo: lo que ve el cliente, cancelar y quién lo lleva. */
@QuarkusTest
class EncargosTest {

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    private static int pedir(String cliente) {
        return como(cliente).body(Map.of("negocio", "encarguitos", "tipo", "Súper o mercado", "modo", "MANDADO",
                        "entregar", "Juárez 10", "zona", "Centro", "mensaje", "tortillas"))
                .when().post("/api/pedidos").then().statusCode(201).extract().path("id");
    }

    private static int repartidor(String dueno, String correo, String negocio) {
        Map<String, Object> m = new HashMap<>(Map.of("telefono", Clientes.telefonoNuevo(), "nombre", "Moto " + correo.charAt(0),
                "correo", correo, "contrasena", "clave-segura-1", "rol", "REPARTIDOR"));
        m.put("negocioSlug", negocio);
        return como(dueno).body(m).when().post("/api/admin/usuarios").then().statusCode(201).extract().path("id");
    }

    private static io.restassured.response.ValidatableResponse estado(String quien, int id, String estado) {
        return como(quien).body(Map.of("estado", estado)).when().put("/api/admin/pedidos/" + id + "/estado").then();
    }

    private static io.restassured.response.ValidatableResponse asignar(String quien, int id, Integer repartidor) {
        Map<String, Object> m = new HashMap<>();
        m.put("repartidorId", repartidor);
        return como(quien).body(m).when().put("/api/admin/pedidos/" + id + "/repartidor").then();
    }

    private static io.restassured.response.ValidatableResponse ver(String cliente, int id) {
        return como(cliente).when().get("/api/clientes/encargos/" + id).then();
    }

    @Test
    void elClienteCancelaSoloAntesDeQueLoAcepten() {
        String ana = Clientes.nuevo("Ana Cancela");
        int id = pedir(ana);
        como(ana).when().get("/api/clientes/encargos?negocio=encarguitos").then().statusCode(200).body("id", hasItem(id));
        ver(ana, id).statusCode(200).body("estado", equalTo("NUEVO")).body("puedeCancelar", equalTo(true));
        // Nadie más lo ve ni lo cancela.
        String otro = Clientes.nuevo("Otro");
        ver(otro, id).statusCode(404);
        como(otro).when().post("/api/clientes/encargos/" + id + "/cancelar").then().statusCode(404);
        given().when().get("/api/clientes/encargos/" + id).then().statusCode(401);

        como(ana).when().post("/api/clientes/encargos/" + id + "/cancelar").then().statusCode(200)
                .body("estado", equalTo("CANCELADO")).body("puedeCancelar", equalTo(false));
        como(ana).when().post("/api/clientes/encargos/" + id + "/cancelar").then().statusCode(409);
        como(ana).when().get("/api/clientes/encargos?negocio=encarguitos").then().body("id", not(hasItem(id)));
        estado(Sesiones.dueno(), id, "ACEPTADO").statusCode(409);

        int aceptado = pedir(ana);
        estado(Sesiones.dueno(), aceptado, "ACEPTADO").statusCode(200);
        como(ana).when().post("/api/clientes/encargos/" + aceptado + "/cancelar").then().statusCode(409)
                .body("mensaje", containsString("Ya aceptaron"));
    }

    @Test
    void elEncargadoAsignaYElClienteVeQuienLoLleva() {
        String dueno = Sesiones.dueno();
        String ana = Clientes.nuevo("Ana Sigue");
        int r1 = repartidor(dueno, "a-encargo@sierrasur.local", "encarguitos");
        int r2 = repartidor(dueno, "b-encargo@sierrasur.local", null);
        int ajeno = repartidor(dueno, "c-encargo@sierrasur.local", "turamohoy");
        try {
            String moto1 = Sesiones.entrar("a-encargo@sierrasur.local", "clave-segura-1");
            String moto2 = Sesiones.entrar("b-encargo@sierrasur.local", "clave-segura-1");
            int id = pedir(ana);
            como(dueno).when().get("/api/admin/pedidos/" + id + "/repartidores").then().statusCode(200)
                    .body("id", hasItem(r1)).body("id", hasItem(r2)).body("id", not(hasItem(ajeno)));
            asignar(moto1, id, r1).statusCode(403);
            asignar(dueno, id, ajeno).statusCode(400);

            // Asignar un pedido nuevo lo acepta.
            asignar(dueno, id, r1).statusCode(200).body("estado", equalTo("ACEPTADO")).body("repartidorId", equalTo(r1));
            ver(ana, id).body("repartidor.nombre", equalTo("Moto a")).body("repartidor.telefono", org.hamcrest.Matchers.notNullValue())
                    .body("puedeCancelar", equalTo(false));
            // Cambiarlo: el anterior ya no lo mueve; el nuevo sí.
            asignar(dueno, id, r2).statusCode(200).body("repartidorId", equalTo(r2));
            estado(moto1, id, "EN_CAMINO").statusCode(409);
            // Se puede dejar libre antes de salir, no en camino.
            asignar(dueno, id, null).statusCode(200).body("repartidorId", nullValue()).body("estado", equalTo("ACEPTADO"));
            estado(moto2, id, "ACEPTADO").statusCode(200).body("repartidorId", equalTo(r2));
            estado(moto2, id, "EN_CAMINO").statusCode(200);
            asignar(dueno, id, null).statusCode(409);
            estado(moto2, id, "ENTREGADO").statusCode(200);
            // Al terminar ya no se da el teléfono del repartidor.
            ver(ana, id).body("estado", equalTo("ENTREGADO")).body("repartidor.nombre", equalTo("Moto b"))
                    .body("repartidor.telefono", nullValue());
            asignar(dueno, id, r1).statusCode(409);
        } finally {
            for (int r : new int[] {r1, r2, ajeno}) {
                como(dueno).body(Map.of("nombre", "Repartidor", "activo", false)).when().put("/api/admin/usuarios/" + r)
                        .then().statusCode(200);
            }
        }
    }

    /** Cancelar y aceptar al mismo tiempo: gana uno, nunca los dos. */
    @Test
    void cancelarYAceptarALaVezNoChocan() throws Exception {
        String dueno = Sesiones.dueno();
        String ana = Clientes.nuevo("Ana Carrera");
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < 5; i++) {
                int id = pedir(ana);
                Callable<Integer> cancela = () -> como(ana).when().post("/api/clientes/encargos/" + id + "/cancelar").statusCode();
                Callable<Integer> acepta = () -> como(dueno).body(Map.of("estado", "ACEPTADO"))
                        .when().put("/api/admin/pedidos/" + id + "/estado").statusCode();
                List<Integer> r = hilos.invokeAll(List.of(cancela, acepta)).stream().map(f -> {
                    try {
                        return f.get();
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }).sorted().toList();
                assertEquals(List.of(200, 409), r);
            }
        } finally {
            hilos.shutdown();
        }
    }

    @Test
    void elAvisoDiceQuienLoLleva() {
        Pedido p = new Pedido();
        p.negocio = new Negocio();
        p.modo = "MANDADO";
        p.estado = Pedido.ACEPTADO;
        assertEquals("Aceptamos tu encargo. En un momento te decimos quién lo lleva.", AvisoDeEncargo.texto(p));
        p.repartidor = new Usuario();
        p.repartidor.nombre = "Luis";
        p.estado = Pedido.EN_CAMINO;
        assertEquals("Luis va en camino con tu encargo.", AvisoDeEncargo.texto(p));
        p.modo = "CITA";
        assertEquals(java.util.Optional.empty(), new AvisoDeEncargo().para(p));
    }
}
