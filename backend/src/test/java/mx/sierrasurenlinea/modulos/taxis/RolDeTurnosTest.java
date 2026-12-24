package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Rol de turnos: la fila, a quién se le ofrece el viaje, rechazos, tiempo vencido y lugares que mueve la base. */
@QuarkusTest
class RolDeTurnosTest {

    @Inject
    RolDeTurnos rol;

    private static final String SLUG = "sitio-azteca";
    private final String sitio = "/api/admin/negocios/" + SLUG + "/taxis";

    private String dueno;
    private Long negocioId;

    private record Chofer(int id, String token) {
    }

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    private static String entrar(String telefono, String contrasena) {
        return given().contentType(ContentType.JSON).body(Map.of("correo", telefono, "contrasena", contrasena))
                .when().post("/api/auth/entrar").then().statusCode(200).extract().path("token");
    }

    /** Sitio Azteca sin choferes ni viajes de otras pruebas y con el rol activo. */
    @BeforeEach
    void sitioVacio() {
        dueno = Sesiones.dueno();
        negocioId = QuarkusTransaction.requiringNew().call(() -> Negocio.porSlug(SLUG).orElseThrow().id);
        activar(false);
        vaciar();
        activar(true);
    }

    @AfterEach
    void comoEstaba() {
        activar(false);
        vaciar();
    }

    private void vaciar() {
        QuarkusTransaction.requiringNew().run(() -> {
            Viaje.update("estado = ?1, cancelado = ?2 where negocio.id = ?3 and estado in ?4", Viaje.CANCELADO, Instant.now(),
                    negocioId, Viaje.ACTIVOS);
            ChoferDia.delete("unidad.id in (select u.id from TaxiUnidad u where u.negocio.id = ?1)", negocioId);
        });
    }

    private void estado(String estado) {
        como(dueno).body(Map.of("estado", estado)).when().put("/api/admin/negocios/" + SLUG + "/estado").then().statusCode(200);
    }

    private void activar(boolean activo) {
        como(dueno).body(Map.of("activo", activo, "segundos", 30)).when().put(sitio + "/rol").then().statusCode(200)
                .body("rolTurnos", equalTo(activo)).body("rolSegundos", equalTo(30));
    }

    private Chofer chofer(String nombre) {
        String tel = Clientes.telefonoNuevo();
        Map<?, ?> alta = como(dueno).body(Map.of("nombre", nombre, "telefono", tel)).when()
                .post(sitio + "/choferes").then().statusCode(201).extract().as(Map.class);
        int id = ((Number) ((Map<?, ?>) alta.get("chofer")).get("id")).intValue();
        como(dueno).body(Map.of("numero", "R" + tel.substring(tel.length() - 6), "titularId", id, "activa", true))
                .when().post(sitio + "/unidades").then().statusCode(201);
        marcar(id, "LLEGADA");
        return new Chofer(id, entrar(tel, (String) alta.get("contrasena")));
    }

    private void marcar(int choferId, String tipo) {
        como(dueno).body(Map.of("tipo", tipo)).when().post(sitio + "/lista/" + choferId).then().statusCode(200);
    }

    private String pasajero() {
        String tel = Clientes.telefonoNuevo();
        String token = Clientes.registrar("Paty Rol", tel, "clave-cliente-1");
        Object id = como(dueno).when().get("/api/admin/clientes?q=" + tel).then().extract().path("clientes[0].id");
        como(dueno).body(Map.of("probador", true)).when().put("/api/admin/clientes/" + id + "/probador").then().statusCode(200);
        return token;
    }

    private int pedir(String pasajero) {
        return como(pasajero).body(Map.of("origen", "Centro", "destino", "Barrio de San José")).when()
                .post("/api/clientes/taxis/sitios/" + SLUG + "/viajes").then().statusCode(201)
                .body("oferta", nullValue()).extract().path("id");
    }

    private ValidatableResponse base() {
        return como(dueno).when().get(sitio + "/viajes").then().statusCode(200);
    }

    private void fila(Integer... choferes) {
        base().body("rol.fila.chofer.id", choferes.length == 0 ? empty() : contains(choferes));
    }

    private static ValidatableResponse ve(Chofer c) {
        return como(c.token()).when().get("/api/chofer/viajes").then().statusCode(200);
    }

    private static ValidatableResponse hace(Chofer c, int viaje, String que, Object cuerpo) {
        return como(c.token()).body(cuerpo).when().post("/api/chofer/viajes/" + viaje + "/" + que).then();
    }

    @Test
    void laTvDeLaBaseMuestraElTableroSinDatosDelPasajero() {
        Chofer luis = chofer("Luis Rol Pérez");
        pedir(pasajero());
        String pantallas = "/api/admin/pantallas/" + SLUG + "/taxis";
        String url = como(dueno).body(Map.of("nombre", "TV de la base")).when().post(pantallas).then().statusCode(201).extract().path("url");
        String tv = "/api/pantalla/taxis/" + url.substring(url.lastIndexOf('/') + 1);
        // El sitio está en pruebas: se ven también los viajes de las cuentas de prueba.
        String cuerpo = given().when().get(tv).then().statusCode(200)
                .body("sitio", equalTo("Sitio Azteca"))
                .body("viajes.origen", contains("Centro")).body("viajes.destino", contains("Barrio de San José"))
                .body("viajes.estado", contains("SOLICITADO")).body("viajes.ofrecidoA", contains("Luis R."))
                .body("rol.chofer", contains("Luis R.")).body("rol[0].ofrecido", org.hamcrest.Matchers.notNullValue())
                .body("unidades.find { it.chofer == 'Luis R.' }.estado", equalTo("EN_SERVICIO"))
                .extract().asString();
        org.junit.jupiter.api.Assertions.assertFalse(cuerpo.contains("Paty") || cuerpo.contains("telefono"), cuerpo);
        estado("PUBLICO");
        try {
            given().when().get(tv).then().statusCode(200).body("viajes", empty());
        } finally {
            estado("PRUEBAS");
        }
        como(luis.token()).when().get(pantallas).then().statusCode(403);
        int id = como(dueno).when().get(pantallas).then().extract().path("[0].id");
        como(dueno).when().delete(pantallas + "/" + id).then().statusCode(204);
        given().when().get(tv).then().statusCode(410);
    }

    @Test
    void elPrimeroRecibeElViajeYAlTerminarVaAlFinal() {
        Chofer ana = chofer("Ana Rol");
        Chofer beto = chofer("Beto Rol");
        fila(ana.id(), beto.id());

        int v = pedir(pasajero());
        ve(ana).body("rol.lugar", equalTo(1)).body("rol.total", equalTo(2)).body("rol.ofrecido", equalTo(v))
                .body("disponibles.id", contains(v));
        ve(beto).body("rol.lugar", equalTo(2)).body("rol.ofrecido", nullValue()).body("disponibles", empty());
        base().body("activos[0].oferta.chofer.id", equalTo(ana.id()));

        hace(beto, v, "tomar", Map.of()).statusCode(409).body(containsString("otro chofer del rol"));
        hace(ana, v, "tomar", Map.of()).statusCode(200).body("enCurso.id", equalTo(v));
        fila(beto.id());
        ve(ana).body("rol.lugar", nullValue());

        hace(ana, v, "estado", Map.of("estado", "A_BORDO")).statusCode(200);
        hace(ana, v, "estado", Map.of("estado", "TERMINADO", "cobrado", 50)).statusCode(200);
        fila(beto.id(), ana.id());
    }

    @Test
    void siRechazaPasaAlFinalYSiNadieQuiereQuedaAbierto() {
        Chofer ana = chofer("Ana Rol");
        Chofer beto = chofer("Beto Rol");
        int v = pedir(pasajero());
        fila(ana.id(), beto.id());

        hace(beto, v, "rechazar", Map.of()).statusCode(409);
        hace(ana, v, "rechazar", Map.of()).statusCode(200).body("disponibles", empty());
        fila(beto.id(), ana.id());
        ve(beto).body("rol.ofrecido", equalTo(v));

        hace(beto, v, "rechazar", Map.of()).statusCode(200);
        base().body("activos[0].oferta.abierto", equalTo(true)).body("activos[0].oferta.chofer", nullValue());
        // Abierto: lo ven los dos y lo toma cualquiera.
        ve(beto).body("disponibles.id", contains(v)).body("rol.ofrecido", nullValue());
        ve(ana).body("disponibles.id", contains(v));
        hace(beto, v, "tomar", Map.of()).statusCode(200).body("enCurso.id", equalTo(v));
        como(dueno).when().get("/api/admin/historial?negocio=" + SLUG).then().statusCode(200)
                .body(containsString("Ana Rol rechazó el viaje"));
    }

    @Test
    void siNoContestaATiempoSeLeOfreceAlQueSigue() {
        Chofer ana = chofer("Ana Rol");
        Chofer beto = chofer("Beto Rol");
        int v = pedir(pasajero());
        ve(ana).body("rol.ofrecido", equalTo(v));

        rol.alDia(negocioId, Instant.now().plusSeconds(20));
        ve(ana).body("rol.ofrecido", equalTo(v));
        rol.alDia(negocioId, Instant.now().plusSeconds(31));
        ve(beto).body("rol.ofrecido", equalTo(v));
        ve(ana).body("rol.ofrecido", nullValue()).body("rol.lugar", equalTo(2));
        hace(ana, v, "tomar", Map.of()).statusCode(409);
    }

    @Test
    void siElPasajeroCancelaAntesDeQueLlegueRecuperaElFrente() {
        Chofer ana = chofer("Ana Rol");
        Chofer beto = chofer("Beto Rol");
        String paty = pasajero();
        int v = pedir(paty);
        ve(ana);
        hace(ana, v, "tomar", Map.of()).statusCode(200);
        fila(beto.id());
        como(paty).body(Map.of()).when().post("/api/clientes/taxis/viajes/" + v + "/cancelar").then().statusCode(200);
        fila(ana.id(), beto.id());

        // Si ya había llegado, no: va al final.
        int otro = pedir(paty);
        ve(ana);
        hace(ana, otro, "tomar", Map.of()).statusCode(200);
        hace(ana, otro, "estado", Map.of("estado", "LLEGO")).statusCode(200);
        fila(beto.id());
        como(paty).body(Map.of()).when().post("/api/clientes/taxis/viajes/" + otro + "/cancelar").then().statusCode(200);
        fila(beto.id(), ana.id());
    }

    @Test
    void laComidaSacaDelRolYElRegresoVaAlFinal() {
        Chofer ana = chofer("Ana Rol");
        Chofer beto = chofer("Beto Rol");
        int v = pedir(pasajero());
        ve(ana).body("rol.ofrecido", equalTo(v));
        como(ana.token()).body(Map.of("tipo", "COMIDA")).when().post("/api/chofer/estado").then().statusCode(200);
        fila(beto.id());
        ve(beto).body("rol.ofrecido", equalTo(v));
        como(ana.token()).body(Map.of("tipo", "REGRESO")).when().post("/api/chofer/estado").then().statusCode(200);
        fila(beto.id(), ana.id());
    }

    @Test
    void dosViajesVanADosChoferesYElQueSueltaNoLoVuelveARecibir() {
        Chofer ana = chofer("Ana Rol");
        Chofer beto = chofer("Beto Rol");
        int uno = pedir(pasajero());
        int dos = pedir(pasajero());
        ve(ana).body("rol.ofrecido", equalTo(uno));
        ve(beto).body("rol.ofrecido", equalTo(dos));

        hace(ana, uno, "tomar", Map.of()).statusCode(200);
        hace(ana, uno, "soltar", Map.of("motivo", "Se ponchó una llanta")).statusCode(200);
        // Beto está contestando el otro; el que soltó Ana espera por él.
        ve(ana).body("rol.ofrecido", nullValue()).body("disponibles", empty());
        hace(beto, dos, "rechazar", Map.of()).statusCode(200);
        ve(beto).body("rol.ofrecido", equalTo(uno));
        ve(ana).body("rol.ofrecido", equalTo(dos));
    }

    @Test
    void laBaseMueveLugaresYAsignaAQuienQuiera() {
        Chofer ana = chofer("Ana Rol");
        Chofer beto = chofer("Beto Rol");
        Chofer caro = chofer("Caro Rol");
        fila(ana.id(), beto.id(), caro.id());
        como(dueno).body(Map.of("lugar", 1)).when().put(sitio + "/rol/" + caro.id()).then().statusCode(200)
                .body("rol.fila.chofer.id", contains(caro.id(), ana.id(), beto.id()));
        como(dueno).when().get("/api/admin/historial?negocio=" + SLUG).then().statusCode(200)
                .body(containsString("Movió a Caro Rol en el rol"));

        int v = pedir(pasajero());
        ve(caro).body("rol.ofrecido", equalTo(v));
        como(dueno).body(Map.of("choferId", beto.id())).when().put(sitio + "/viajes/" + v + "/chofer").then().statusCode(200)
                .body("activos[0].oferta", nullValue());
        // Caro conserva su lugar: no fue su culpa.
        fila(caro.id(), ana.id());
        como(dueno).body(Map.of("lugar", 1)).when().put(sitio + "/rol/" + beto.id()).then().statusCode(409);
    }

    @Test
    void apagadoCualquieraTomaElViaje() {
        Chofer ana = chofer("Ana Rol");
        Chofer beto = chofer("Beto Rol");
        int v = pedir(pasajero());
        ve(ana).body("rol.ofrecido", equalTo(v));
        activar(false);
        base().body("rol.activo", equalTo(false)).body("rol.fila", empty()).body("activos[0].oferta", nullValue());
        ve(ana).body("rol.activo", equalTo(false)).body("disponibles.id", contains(v));
        hace(beto, v, "tomar", Map.of()).statusCode(200);
    }

    @Test
    void soloElPresidenteLoActivaYElTiempoTieneLimites() {
        String tel = Clientes.telefonoNuevo();
        como(dueno).body(Map.of("nombre", "Base rol", "telefono", tel, "contrasena", "clave-segura-9",
                "negocioSlug", SLUG, "rol", "BASE")).when().post("/api/admin/usuarios").then().statusCode(201);
        como(entrar(tel, "clave-segura-9")).body(Map.of("activo", false, "segundos", 30)).when().put(sitio + "/rol")
                .then().statusCode(403);
        como(dueno).body(Map.of("activo", true, "segundos", 5)).when().put(sitio + "/rol").then().statusCode(400);
    }

    /** Más consultas a la vez que conexiones a la base: cada una debe usar solo una, o se quedan esperando entre sí. */
    @Test
    void muchasConsultasALaVezNoAgotanLasConexiones() throws Exception {
        Chofer ana = chofer("Ana Rol");
        String pantallas = "/api/admin/pantallas/" + SLUG + "/taxis";
        var creada = como(dueno).body(Map.of("nombre", "TV de carga")).when().post(pantallas).then().statusCode(201).extract();
        String url = creada.path("url");
        String tv = "/api/pantalla/taxis/" + url.substring(url.lastIndexOf('/') + 1);
        var hilos = Executors.newFixedThreadPool(24);
        try {
            List<Callable<Integer>> tareas = new java.util.ArrayList<>();
            for (int i = 0; i < 40; i++) {
                tareas.add(() -> como(ana.token()).when().get("/api/chofer/viajes").statusCode());
                tareas.add(() -> como(dueno).when().get(sitio + "/viajes").statusCode());
                tareas.add(() -> given().when().get(tv).statusCode());
            }
            for (var f : hilos.invokeAll(tareas)) {
                assertEquals(200, f.get());
            }
        } finally {
            hilos.shutdownNow();
            como(dueno).when().delete(pantallas + "/" + creada.path("id")).then().statusCode(204);
        }
    }

    /** Consultas, rechazos y cambios al mismo tiempo: sin bloqueos cruzados y con una sola oferta por viaje. */
    @Test
    void aguantaVariosALaVez() throws Exception {
        List<Chofer> todos = List.of(chofer("Uno Rol"), chofer("Dos Rol"), chofer("Tres Rol"), chofer("Cuatro Rol"));
        int v = pedir(pasajero());
        int w = pedir(pasajero());
        var hilos = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Integer>> tareas = new java.util.ArrayList<>();
            for (int i = 0; i < 6; i++) {
                for (Chofer c : todos) {
                    tareas.add(() -> como(c.token()).when().get("/api/chofer/viajes").statusCode());
                    tareas.add(() -> como(c.token()).body(Map.of()).when().post("/api/chofer/viajes/" + v + "/tomar").statusCode());
                    tareas.add(() -> como(c.token()).body(Map.of()).when().post("/api/chofer/viajes/" + w + "/rechazar").statusCode());
                }
                tareas.add(() -> como(dueno).when().get(sitio + "/viajes").statusCode());
            }
            for (var f : hilos.invokeAll(tareas)) {
                org.hamcrest.MatcherAssert.assertThat(List.of(200, 409), hasItem(f.get()));
            }
        } finally {
            hilos.shutdownNow();
        }
        int tomaron = 0;
        for (Chofer c : todos) {
            Integer suyo = ve(c).extract().path("enCurso.id");
            tomaron += suyo == null ? 0 : 1;
        }
        assertEquals(1, tomaron, "un solo chofer se queda con el viaje");
        base().body("rol.fila", hasSize(3));
    }
}
