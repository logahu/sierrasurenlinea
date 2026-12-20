package mx.sierrasurenlinea.plataforma.seguridad;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;

/** Frenos por IP al crear cuenta e iniciar sesión, que no se saltan cambiando X-Forwarded-For. */
@QuarkusTest
class LimitesAccesoTest {

    @Inject
    LimitesAcceso limites;

    @AfterEach
    void restaurar() {
        limites.registro.maximo(100_000);
        limites.entrar.maximo(100_000);
        limites.registro.olvidar();
        limites.entrar.olvidar();
    }

    private static io.restassured.specification.RequestSpecification desde(String cf, String xff) {
        return given().contentType(ContentType.JSON).header("CF-Connecting-IP", cf).header("X-Forwarded-For", xff);
    }

    @Test
    void entrarAlPanelSeFrenaPorIpAunqueCambieXForwardedFor() {
        limites.entrar.maximo(3);
        Map<String, String> malo = Map.of("correo", "nadie@ejemplo.mx", "contrasena", "equivocada-123");
        for (int i = 0; i < 3; i++) {
            desde("200.10.0.1", "1.1.1." + i).body(malo).post("/api/auth/entrar").then().statusCode(401);
        }
        desde("200.10.0.1", "9.9.9.9").body(malo).post("/api/auth/entrar").then().statusCode(429)
                .body("mensaje", containsString("Demasiados intentos"));
        // Otra IP real sigue pudiendo intentar.
        desde("200.10.0.2", "9.9.9.9").body(malo).post("/api/auth/entrar").then().statusCode(401);
    }

    @Test
    void entrarComoClienteSeFrenaPorIp() {
        limites.entrar.maximo(2);
        Map<String, String> malo = Map.of("telefono", "9510000000", "contrasena", "equivocada-123");
        desde("200.11.0.1", "1.1.1.1").body(malo).post("/api/clientes/entrar").then().statusCode(401);
        desde("200.11.0.1", "1.1.1.2").body(malo).post("/api/clientes/entrar").then().statusCode(401);
        desde("200.11.0.1", "1.1.1.3").body(malo).post("/api/clientes/entrar").then().statusCode(429);
    }

    @Test
    void crearCuentasSeFrenaPorIp() {
        limites.registro.maximo(1);
        // Datos inválidos a propósito: el freno va antes de validar, así no se crea nada.
        Map<String, Object> r = Map.of("nombre", "Prueba", "telefono", "123", "contrasena", "x",
                "aceptaPrivacidad", true, "aceptaTerminos", true);
        desde("200.12.0.1", "1.1.1.1").body(r).post("/api/clientes/registro").then().statusCode(400);
        desde("200.12.0.1", "2.2.2.2").body(r).post("/api/clientes/registro").then().statusCode(429)
                .body("mensaje", containsString("muchas cuentas"));
    }
}
