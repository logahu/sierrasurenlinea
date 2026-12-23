package mx.sierrasurenlinea.modulos.taxis;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import mx.sierrasurenlinea.plataforma.colonias.Colonia;
import mx.sierrasurenlinea.plataforma.comun.Hora;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Recargo nocturno: horario que cruza la medianoche, viajes de ahora y programados, y quién lo cambia. */
@QuarkusTest
class RecargoNocturnoTest {

    private static final String SITIO = "/api/admin/negocios/sitio-azteca/taxis";
    private static final String DESTINO = "Colonia de Noche";

    private String dueno;

    @BeforeEach
    void entrar() {
        dueno = Sesiones.dueno();
    }

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    private void recargo(int monto, String inicio, String fin) {
        como(dueno).body(Map.of("monto", monto, "inicio", inicio, "fin", fin)).when().put(SITIO + "/nocturno")
                .then().statusCode(200).body("nocturno.monto", equalTo((float) monto)).body("nocturno.inicio", equalTo(inicio));
    }

    @AfterEach
    void comoEstaba() {
        Hora.usarReloj(null);
        recargo(0, "22:00", "06:00");
        QuarkusTransaction.requiringNew().run(() -> Colonia.delete("nombre", DESTINO));
    }

    /** Pide un viaje (null = ahora), revisa lo que se le cobra y lo cancela. */
    private void pide(String pasajero, String destino, Instant programado, Float estimado, float recargo) {
        Map<String, Object> s = new HashMap<>(Map.of("origen", "Centro", "destino", destino));
        s.put("programadoPara", programado == null ? null : programado.toString());
        Map<?, ?> v = como(pasajero).body(s).when().post("/api/clientes/taxis/sitios/sitio-azteca/viajes").then().statusCode(201)
                .body("estimado", estimado == null ? nullValue() : equalTo(estimado))
                .extract().as(Map.class);
        assertEquals(recargo, ((Number) v.get("recargo")).floatValue());
        como(pasajero).body(Map.of()).when().post("/api/clientes/taxis/viajes/" + v.get("id") + "/cancelar").then().statusCode(200);
    }

    @Test
    void elHorarioPuedeCruzarLaMedianoche() {
        TaxiSitio t = new TaxiSitio();
        t.nocturnoMonto = BigDecimal.TEN;
        assertEquals(BigDecimal.ZERO, t.recargoA(LocalTime.of(21, 59)));
        assertEquals(BigDecimal.TEN, t.recargoA(LocalTime.of(22, 0)));
        assertEquals(BigDecimal.TEN, t.recargoA(LocalTime.MIDNIGHT));
        assertEquals(BigDecimal.TEN, t.recargoA(LocalTime.of(5, 59)));
        assertEquals(BigDecimal.ZERO, t.recargoA(LocalTime.of(6, 0)));
        t.nocturnoInicio = LocalTime.of(1, 0);
        t.nocturnoFin = LocalTime.of(5, 0);
        assertEquals(BigDecimal.ZERO, t.recargoA(LocalTime.of(23, 0)));
        assertEquals(BigDecimal.TEN, t.recargoA(LocalTime.of(1, 0)));
        assertEquals(BigDecimal.ZERO, t.recargoA(LocalTime.of(5, 0)));
    }

    @Test
    void seSumaSegunLaHoraDelViaje() {
        como(dueno).body(Map.of("nombre", DESTINO, "tipo", "Colonia", "zona", "Centro")).when()
                .post("/api/admin/colonias").then().statusCode(201);
        String tel = Clientes.telefonoNuevo();
        String pasajero = Clientes.registrar("Nico Noche", tel, "clave-cliente-1");
        Object id = como(dueno).when().get("/api/admin/clientes?q=" + tel).then().extract().path("clientes[0].id");
        como(dueno).body(Map.of("probador", true)).when().put("/api/admin/clientes/" + id + "/probador").then().statusCode(200);
        float tarifa = QuarkusTransaction.requiringNew().call(() -> Viajes.estimado(
                mx.sierrasurenlinea.plataforma.catalogo.model.Negocio.porSlug("sitio-azteca").orElseThrow(), DESTINO)).floatValue();

        ZonedDateTime noche = ZonedDateTime.now(Hora.ZONA).withHour(23).withMinute(30);
        Hora.usarReloj(Clock.fixed(noche.toInstant(), Hora.ZONA));
        pide(pasajero, DESTINO, null, tarifa, 0f); // sin recargo configurado
        recargo(10, "22:00", "06:00");
        pide(pasajero, DESTINO, null, tarifa + 10, 10f);
        pide(pasajero, "Un rancho sin zona", null, null, 10f);

        Hora.usarReloj(Clock.fixed(noche.withHour(12).toInstant(), Hora.ZONA));
        pide(pasajero, DESTINO, null, tarifa, 0f);

        // Programado: cuenta la hora del viaje, no la de ahora.
        recargo(10, "20:00", "06:00");
        ZonedDateTime manana = ZonedDateTime.now(Hora.ZONA).plusDays(1).withMinute(0).withSecond(0).withNano(0);
        pide(pasajero, DESTINO, manana.withHour(20).toInstant(), tarifa + 10, 10f);
        pide(pasajero, DESTINO, manana.withHour(12).toInstant(), tarifa, 0f);

        como(pasajero).when().get("/api/negocios/sitio-azteca/taxis/nocturno").then().statusCode(200)
                .body("monto", equalTo(10f)).body("inicio", equalTo("20:00")).body("fin", equalTo("06:00"));
        como(pasajero).when().get("/api/negocios/turamohoy/taxis/nocturno").then().statusCode(404);
        como(dueno).when().get("/api/admin/historial?negocio=sitio-azteca").then().statusCode(200)
                .body(containsString("Cambió el recargo nocturno"));
    }

    @Test
    void laBaseNoLoCambiaYSeRevisanLosDatos() {
        String tel = Clientes.telefonoNuevo();
        como(dueno).body(Map.of("nombre", "Base noche", "telefono", tel, "contrasena", "clave-segura-9",
                "negocioSlug", "sitio-azteca", "rol", "BASE")).when().post("/api/admin/usuarios").then().statusCode(201);
        String base = given().contentType(ContentType.JSON).body(Map.of("correo", tel, "contrasena", "clave-segura-9"))
                .when().post("/api/auth/entrar").then().statusCode(200).extract().path("token");
        como(base).body(Map.of("monto", 10, "inicio", "22:00", "fin", "06:00")).when().put(SITIO + "/nocturno")
                .then().statusCode(403);
        como(dueno).body(Map.of("monto", -5, "inicio", "22:00", "fin", "06:00")).when().put(SITIO + "/nocturno")
                .then().statusCode(400);
        como(dueno).body(Map.of("monto", 10, "inicio", "22:00", "fin", "22:00")).when().put(SITIO + "/nocturno")
                .then().statusCode(400);
    }
}
