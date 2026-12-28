package mx.sierrasurenlinea.modulos.taxis;

import io.restassured.http.ContentType;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;

import java.util.Map;

import static io.restassured.RestAssured.given;

/** El presidente (encargado) de Sitio Azteca para las pruebas: solo puede haber uno por sitio. */
final class PresidenteAzteca {

    private static String token;

    private PresidenteAzteca() {
    }

    static synchronized String token(String dueno) {
        if (token == null) {
            String tel = Clientes.telefonoNuevo();
            given().auth().oauth2(dueno).contentType(ContentType.JSON)
                    .body(Map.of("nombre", "Presidente Azteca", "telefono", tel, "contrasena", "clave-segura-9",
                            "negocioSlug", "sitio-azteca", "rol", "ENCARGADO"))
                    .when().post("/api/admin/usuarios").then().statusCode(201);
            token = given().contentType(ContentType.JSON).body(Map.of("correo", tel, "contrasena", "clave-segura-9"))
                    .when().post("/api/auth/entrar").then().statusCode(200).extract().path("token");
        }
        return token;
    }
}
