package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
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
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** El chofer ocupado con pasaje por fuera de la app: ni viajes ni mapa del pasajero, y al final del rol al volver. */
@QuarkusTest
class ChoferOcupadoTest {

    private static final String SITIO = "/api/admin/negocios/sitio-azteca/taxis";

    @Inject
    OcupadosOlvidados olvidados;

    @Inject
    Viajes viajes;

    private String dueno;
    private Long negocioId;

    private record Chofer(int id, String token) {
    }

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    @BeforeEach
    void sitioVacio() {
        dueno = Sesiones.dueno();
        negocioId = QuarkusTransaction.requiringNew().call(() -> Negocio.porSlug("sitio-azteca").orElseThrow().id);
        rol(false);
        vaciar();
    }

    @AfterEach
    void comoEstaba() {
        rol(false);
        vaciar();
    }

    private void vaciar() {
        QuarkusTransaction.requiringNew().run(() -> {
            Viaje.update("estado = ?1, cancelado = ?2 where negocio.id = ?3 and estado in ?4", Viaje.CANCELADO, Instant.now(),
                    negocioId, List.of(Viaje.SOLICITADO, Viaje.ASIGNADO, Viaje.LLEGO, Viaje.A_BORDO, Viaje.PROGRAMADO));
            MovimientoAsistencia.delete("negocio.id", negocioId);
            UbicacionChofer.delete("negocio.id", negocioId);
            ChoferDia.delete("unidad.id in (select u.id from TaxiUnidad u where u.negocio.id = ?1)", negocioId);
        });
    }

    private void rol(boolean activo) {
        como(dueno).body(Map.of("activo", activo, "segundos", 30)).when().put(SITIO + "/rol").then().statusCode(200);
    }

    private Chofer chofer(String nombre) {
        String tel = Clientes.telefonoNuevo();
        Map<?, ?> alta = como(dueno).body(Map.of("nombre", nombre, "telefono", tel)).when()
                .post(SITIO + "/choferes").then().statusCode(201).extract().as(Map.class);
        int id = ((Number) ((Map<?, ?>) alta.get("chofer")).get("id")).intValue();
        como(dueno).body(Map.of("numero", "O" + tel.substring(tel.length() - 6), "titularId", id, "activa", true))
                .when().post(SITIO + "/unidades").then().statusCode(201);
        marcar(id, "LLEGADA");
        String token = given().contentType(ContentType.JSON).body(Map.of("correo", tel, "contrasena", alta.get("contrasena")))
                .when().post("/api/auth/entrar").then().statusCode(200).extract().path("token");
        return new Chofer(id, token);
    }

    private ValidatableResponse marcar(int chofer, String tipo) {
        return como(dueno).body(Map.of("tipo", tipo)).when().post(SITIO + "/lista/" + chofer).then().statusCode(200);
    }

    private static ValidatableResponse estado(Chofer c, String tipo) {
        return como(c.token()).body(Map.of("tipo", tipo)).when().post("/api/chofer/estado").then();
    }

    private String pasajero() {
        String tel = Clientes.telefonoNuevo();
        String token = Clientes.registrar("Paty Ocupado", tel, "clave-cliente-1");
        Object id = como(dueno).when().get("/api/admin/clientes?q=" + tel).then().extract().path("clientes[0].id");
        como(dueno).body(Map.of("probador", true)).when().put("/api/admin/clientes/" + id + "/probador").then().statusCode(200);
        return token;
    }

    private int pedir() {
        return como(pasajero()).body(Map.of("origen", "Centro", "destino", "Barrio de San José")).when()
                .post("/api/clientes/taxis/sitios/sitio-azteca/viajes").then().statusCode(201).extract().path("id");
    }

    private static ValidatableResponse ve(Chofer c) {
        return como(c.token()).when().get("/api/chofer/viajes").then().statusCode(200);
    }

    private int libres() {
        return QuarkusTransaction.requiringNew().call(() -> Viajes.libres(Negocio.findById(negocioId)).size());
    }

    @Test
    void ocupadoNoRecibeViajesYLaBaseLoSigueViendo() {
        Chofer ana = chofer("Ana Ocupada");
        int viaje = pedir();
        ve(ana).body("disponibles.id", hasItem(viaje));
        Map<String, Object> aqui = Map.of("lat", 16.33, "lng", -96.59);
        como(ana.token()).body(aqui).when().post("/api/chofer/ubicacion").then().statusCode(204);

        estado(ana, "OCUPADO").statusCode(200).body("dia.estado", equalTo("OCUPADO")).body("acciones", contains("REGRESO"))
                .body("proximoProgramado", nullValue());
        estado(ana, "OCUPADO").statusCode(409);
        assertEquals(0, libres());
        ve(ana).body("puedeTomar", equalTo(false)).body("disponibles", empty());
        como(ana.token()).when().post("/api/chofer/viajes/" + viaje + "/tomar").then().statusCode(409)
                .body(containsString("Márcate libre"));
        como(dueno).body(Map.of("choferId", ana.id())).when().put(SITIO + "/viajes/" + viaje + "/chofer").then().statusCode(409)
                .body(containsString("está ocupado"));

        // La base conserva su ubicación y el celular la sigue mandando.
        String taxi = "find { it.chofer.id == " + ana.id() + " }";
        como(dueno).when().get(SITIO + "/mapa").then().statusCode(200).body(taxi + ".estado", equalTo("OCUPADO"));
        como(ana.token()).body(aqui).when().post("/api/chofer/ubicacion").then().statusCode(204);

        // El motivo es opcional, se pone después y queda en el historial al quedar libre.
        como(ana.token()).body(Map.of("motivo", "Me hizo la parada")).when().put("/api/chofer/ocupado").then().statusCode(200)
                .body("dia.motivo", equalTo("Me hizo la parada"));
        estado(ana, "REGRESO").statusCode(200).body("dia.estado", equalTo("EN_SERVICIO"));
        como(ana.token()).body(Map.of("motivo", "Me llamaron")).when().put("/api/chofer/ocupado").then().statusCode(409);
        assertEquals(1, libres());
        List<String> detalles = como(dueno).when().get("/api/admin/historial?entidad=ASISTENCIA").then().statusCode(200)
                .extract().path("renglones.detalle");
        org.hamcrest.MatcherAssert.assertThat(detalles, hasItem(containsString("estar ocupado: Me hizo la parada")));
    }

    @Test
    void laBaseLoMarcaYLoLibera() {
        Chofer ana = chofer("Ana Ocupada");
        String fila = "find { it.chofer?.id == " + ana.id() + " }";
        marcar(ana.id(), "OCUPADO").body(fila + ".dia.estado", equalTo("OCUPADO")).body(fila + ".acciones", contains("REGRESO"));
        marcar(ana.id(), "REGRESO").body(fila + ".dia.estado", equalTo("EN_SERVICIO"));
    }

    @Test
    void conViajeDeLaAppNoSeMarcaOcupado() {
        Chofer ana = chofer("Ana Ocupada");
        int viaje = pedir();
        como(ana.token()).when().post("/api/chofer/viajes/" + viaje + "/tomar").then().statusCode(200);
        estado(ana, "OCUPADO").statusCode(409);
    }

    @Test
    void conRolSaleDeLaFilaYVuelveAlFinal() {
        rol(true);
        Chofer ana = chofer("Ana Ocupada");
        Chofer beto = chofer("Beto Libre");
        int viaje = pedir();
        ve(ana).body("rol.ofrecido", equalTo(viaje));
        estado(ana, "OCUPADO").statusCode(200);
        ve(beto).body("rol.ofrecido", equalTo(viaje));
        estado(ana, "REGRESO").statusCode(200);
        como(dueno).when().get(SITIO + "/viajes").then().statusCode(200)
                .body("rol.fila.chofer.id", contains(beto.id(), ana.id()));
    }

    @Test
    void elProgramadoSeAdvierteYPasaAOtroSiSigueOcupado() {
        Chofer ana = chofer("Ana Ocupada");
        int viaje = pedir();
        // Programado a mano para no depender de la hora del turno del sitio.
        QuarkusTransaction.requiringNew().run(() -> {
            Viaje v = Viaje.findById((long) viaje);
            v.estado = Viaje.PROGRAMADO;
            v.programadoPara = Instant.now().plusSeconds(40 * 60);
            v.chofer = Usuario.findById((long) ana.id());
        });
        estado(ana, "OCUPADO").statusCode(200).body("proximoProgramado", notNullValue());
        viajes.procesarProgramados(Instant.now().plusSeconds(21 * 60));
        como(dueno).when().get(SITIO + "/viajes").then().statusCode(200)
                .body("activos.find { it.id == " + viaje + " }.estado", equalTo("SOLICITADO"))
                .body("activos.find { it.id == " + viaje + " }.chofer", nullValue());
    }

    @Test
    void seAvisaUnaVezAlChoferYUnaALaBase() {
        Chofer ana = chofer("Ana Ocupada");
        estado(ana, "OCUPADO").statusCode(200);
        Instant desde = Instant.now();
        assertEquals(0, olvidados.revisar(desde.plusSeconds(19 * 60)));
        assertEquals(1, olvidados.revisar(desde.plusSeconds(21 * 60)));
        assertEquals(0, olvidados.revisar(desde.plusSeconds(30 * 60)));
        assertEquals(1, olvidados.revisar(desde.plusSeconds(46 * 60)));
        assertEquals(0, olvidados.revisar(desde.plusSeconds(90 * 60)));
        como(ana.token()).when().get("/api/chofer/hoy").then().body("dia.estado", equalTo("OCUPADO"));

        // Quien ya se marcó libre no recibe avisos.
        estado(ana, "REGRESO").statusCode(200);
        estado(ana, "OCUPADO").statusCode(200);
        estado(ana, "REGRESO").statusCode(200);
        assertEquals(0, olvidados.revisar(desde.plusSeconds(3 * 3600)));
        como(ana.token()).when().get("/api/chofer/hoy").then().body("acciones", not(hasItem("REGRESO")));
    }
}
