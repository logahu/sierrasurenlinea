package mx.sierrasurenlinea.plataforma.catalogo;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Paso 5a: los módulos de cada negocio salen de {@code negocio_modulo} y no de banderas en {@code negocio}. */
@QuarkusTest
class ModulosDeNegocioTest {

    private static final String AGENDA = "/api/admin/agenda/negocios/estudio-melgarejo/configuracion";

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    private static Negocio negocio(String slug) {
        return QuarkusTransaction.requiringNew().call(() -> Negocio.porSlug(slug).orElseThrow());
    }

    private static boolean columnaVieja(String columna, String slug) {
        return QuarkusTransaction.requiringNew().call(() -> (Boolean) Negocio.getEntityManager()
                .createNativeQuery("select " + columna + " from negocio where slug = ?1")
                .setParameter(1, slug).getSingleResult());
    }

    @Test
    void laMigracionPasaLasBanderasViejasAModulos() {
        assertTrue(negocio("sitio-azteca").tieneModulo(Modulo.TAXIS), "giro transporte → taxis");
        assertTrue(negocio("estudio-melgarejo").tieneModulo(Modulo.AGENDA), "agenda_activa → agenda");
        Negocio flores = negocio("turamohoy");
        assertFalse(flores.tieneModulo(Modulo.TAXIS));
        assertFalse(flores.tieneModulo(Modulo.AGENDA));
        assertEquals(List.of(Modulo.TAXIS), negocio("sitio-azteca").modulosActivos());
    }

    @Test
    void elPanelRecibeLosModulosPrendidos() {
        String dueno = Sesiones.dueno();
        como(dueno).when().get("/api/admin/negocios/estudio-melgarejo").then().statusCode(200)
                .body("modulos", hasItem(Modulo.AGENDA)).body("agendaActiva", equalTo(true));
        como(dueno).when().get("/api/admin/negocios/turamohoy").then().statusCode(200)
                .body("modulos", not(hasItem(Modulo.AGENDA))).body("agendaActiva", equalTo(false));
    }

    @Test
    @SuppressWarnings("unchecked")
    void apagarLaAgendaCambiaElModuloYLaColumnaVieja() {
        String dueno = Sesiones.dueno();
        Map<String, Object> antes = como(dueno).when().get(AGENDA).then().statusCode(200).extract().as(Map.class);
        Map<String, Object> apagada = new HashMap<>(antes);
        apagada.put("activa", false);
        try {
            como(dueno).body(apagada).when().put(AGENDA).then().statusCode(200).body("activa", equalTo(false));
            assertFalse(negocio("estudio-melgarejo").tieneModulo(Modulo.AGENDA));
            assertFalse(columnaVieja("agenda_activa", "estudio-melgarejo"), "la columna vieja sigue al día");
            como(dueno).when().get("/api/admin/negocios/estudio-melgarejo").then().statusCode(200)
                    .body("agendaActiva", equalTo(false)).body("modulos", not(hasItem(Modulo.AGENDA)));
        } finally {
            como(dueno).body(antes).when().put(AGENDA).then().statusCode(200).body("activa", equalTo(true));
        }
        assertTrue(negocio("estudio-melgarejo").tieneModulo(Modulo.AGENDA));
        assertTrue(columnaVieja("agenda_activa", "estudio-melgarejo"));
    }
}
