package mx.sierrasurenlinea.plataforma.catalogo;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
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
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Paso 7: el administrador da de alta negocios (con módulos y encargado) y prende o apaga sus módulos. */
@QuarkusTest
class AltaDeNegociosTest {

    private static final String NEGOCIOS = "/api/admin/negocios";

    /** Negocios que crea cada prueba; se borran al final para no alterar a las demás. */
    private final List<String> creados = new ArrayList<>();

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    private static Map<String, Object> alta(String nombre, String giro, Object... extra) {
        Map<String, Object> m = new HashMap<>(Map.of("nombre", nombre, "giro", giro, "whatsapp", "9511234567"));
        for (int i = 0; i < extra.length; i += 2) {
            m.put((String) extra[i], extra[i + 1]);
        }
        return m;
    }

    private String crear(String token, Map<String, Object> datos) {
        String slug = como(token).body(datos).when().post(NEGOCIOS).then().statusCode(201).extract().path("slug");
        creados.add(slug);
        return slug;
    }

    @AfterEach
    void borrarLosCreados() {
        QuarkusTransaction.requiringNew().run(() -> {
            var em = Negocio.getEntityManager();
            for (String slug : creados) {
                Negocio.porSlug(slug).ifPresent(n -> {
                    em.createNativeQuery("delete from bitacora where negocio_id = ?1").setParameter(1, n.id).executeUpdate();
                    em.createNativeQuery("delete from usuario where negocio_id = ?1").setParameter(1, n.id).executeUpdate();
                    em.createNativeQuery("delete from negocio_modulo where negocio_id = ?1").setParameter(1, n.id).executeUpdate();
                    em.createNativeQuery("delete from agenda_config where negocio_id = ?1").setParameter(1, n.id).executeUpdate();
                    em.createNativeQuery("delete from negocio where id = ?1").setParameter(1, n.id).executeUpdate();
                });
            }
        });
        creados.clear();
    }

    @Test
    void elAdministradorDaDeAltaUnNegocioEnPruebasConModulosYEncargado() {
        String dueno = Sesiones.dueno();
        String telefono = Clientes.telefonoNuevo();
        Map<String, Object> datos = alta("Consultorio Dental Sonrisa", "servicios",
                "modulos", List.of("agenda", "whatsapp"),
                "colorPrimario", "#1E6FA8",
                "encargado", Map.of("nombre", "Dra. Sonrisa", "telefono", telefono, "correo", "sonrisa@sierrasur.local",
                        "contrasena", "clave-segura-7"));
        String slug = crear(dueno, datos);

        como(dueno).when().get(NEGOCIOS + "/" + slug).then().statusCode(200)
                .body("slug", equalTo("consultorio-dental-sonrisa"))
                .body("estado", equalTo("PRUEBAS"))
                .body("tipo", equalTo("VENTA"))
                .body("whatsapp", equalTo("529511234567"))
                .body("colorPrimario", equalTo("#1e6fa8"))
                .body("portadaUrl", equalTo(AltaDeNegocios.PORTADA))
                .body("giro", equalTo("servicios"))
                .body("modulos", contains(Modulo.AGENDA, Modulo.WHATSAPP))
                .body("agendaActiva", equalTo(true))
                .body("modoPedido", equalTo("CITA")) // con agenda vende por cita (catálogo con duraciones)
                .body("encargado", equalTo("Dra. Sonrisa"));
        // En pruebas: el público no lo ve.
        given().when().get("/api/negocios").then().statusCode(200).body("slug", not(hasItem(slug)));
        // El encargado entra y solo ve su negocio.
        String encargado = Sesiones.entrar("sonrisa@sierrasur.local", "clave-segura-7");
        como(encargado).when().get(NEGOCIOS).then().statusCode(200).body("slug", contains(slug));
        // Y no puede dar de alta negocios ni cambiar módulos.
        como(encargado).body(alta("Otro", "servicios")).when().post(NEGOCIOS).then().statusCode(403);
        como(encargado).body(Map.of("activo", false)).when().put(NEGOCIOS + "/" + slug + "/modulos/agenda")
                .then().statusCode(403);
    }

    @Test
    void laDireccionSeSugiereSinRepetirYLaEscritaSeValida() {
        String dueno = Sesiones.dueno();
        // Ya existe /estudio-melgarejo: la sugerida lleva -2.
        String slug = crear(dueno, alta("Estudio Melgarejo", "belleza"));
        como(dueno).when().get(NEGOCIOS + "/" + slug).then().body("slug", equalTo("estudio-melgarejo-2"));

        como(dueno).body(alta("Otro", "belleza", "slug", "estudio-melgarejo")).when().post(NEGOCIOS)
                .then().statusCode(409).body(containsString("Ya hay un negocio"));
        como(dueno).body(alta("Otro", "belleza", "slug", "admin")).when().post(NEGOCIOS)
                .then().statusCode(400).body(containsString("ya la usa el sitio"));
        como(dueno).body(alta("Otro", "belleza", "slug", "Con Espacios")).when().post(NEGOCIOS)
                .then().statusCode(400);
        como(dueno).body(alta("Otro", "no-existe")).when().post(NEGOCIOS)
                .then().statusCode(400).body(containsString("giro"));
        como(dueno).body(alta("Otro", "belleza", "modulos", List.of("cohetes"))).when().post(NEGOCIOS)
                .then().statusCode(400).body(containsString("módulo"));
    }

    @Test
    void elGiroYaNoDecideLosModulos() {
        // Paso 8: las pantallas de taxis salen del módulo, no del giro Transporte.
        String dueno = Sesiones.dueno();
        String sinTaxis = crear(dueno, alta("Mudanzas Libertad", "transporte"));
        como(dueno).when().get(NEGOCIOS + "/" + sinTaxis).then().body("modulos", empty())
                .body("modoPedido", equalTo("COMPRA")); // sin agenda: el que toca por su tipo
        String sitio = crear(dueno, alta("Sitio Libertad", "transporte", "modulos", List.of("taxis")));
        como(dueno).when().get(NEGOCIOS + "/" + sitio).then().body("modulos", contains(Modulo.TAXIS));
    }

    @Test
    @SuppressWarnings("unchecked")
    void elEncargadoNoPrendeNiApagaLaAgenda() {
        String dueno = Sesiones.dueno();
        String slug = crear(dueno, alta("Barbería Don Beto", "belleza", "modulos", List.of("agenda"),
                "encargado", Map.of("nombre", "Don Beto", "telefono", Clientes.telefonoNuevo(),
                        "correo", "donbeto@sierrasur.local", "contrasena", "clave-segura-7")));
        String agenda = "/api/admin/agenda/negocios/" + slug + "/configuracion";
        String encargado = Sesiones.entrar("donbeto@sierrasur.local", "clave-segura-7");
        Map<String, Object> config = new HashMap<>(como(encargado).when().get(agenda).then().statusCode(200)
                .extract().as(Map.class));
        config.put("horario", Map.of("1", List.of("10:00", "18:00")));
        config.put("activa", false);
        // El encargado cambia el horario, pero la agenda sigue prendida.
        como(encargado).body(config).when().put(agenda).then().statusCode(200).body("activa", equalTo(true));
        // El administrador sí la apaga.
        como(dueno).body(config).when().put(agenda).then().statusCode(200).body("activa", equalTo(false));
        como(dueno).when().get(NEGOCIOS + "/" + slug).then().body("modulos", empty());
    }

    @Test
    void elSitioPublicoRecibeLosModulos() {
        given().when().get("/api/negocios/estudio-melgarejo").then().statusCode(404); // en pruebas
        given().when().get("/api/negocios/turamohoy").then().statusCode(200).body("modulos", empty());
    }

    @Test
    void siElEncargadoNoSePuedeCrearNoQuedaElNegocio() {
        String dueno = Sesiones.dueno();
        String telefono = Clientes.telefonoNuevo();
        String primero = crear(dueno, alta("Taller Uno", "talleres",
                "encargado", Map.of("nombre", "Encargado Uno", "telefono", telefono, "contrasena", "clave-segura-7")));
        como(dueno).body(alta("Taller Dos", "talleres",
                        "encargado", Map.of("nombre", "Encargado Dos", "telefono", telefono, "contrasena", "clave-segura-7")))
                .when().post(NEGOCIOS).then().statusCode(409).body(containsString("ya es de"));
        assertFalse(QuarkusTransaction.requiringNew().call(() -> Negocio.porSlug("taller-dos").isPresent()),
                "el alta es todo o nada");
        como(dueno).when().get(NEGOCIOS + "/" + primero).then().body("encargado", equalTo("Encargado Uno"));
    }

    @Test
    void elAdministradorPrendeYApagaModulos() {
        String dueno = Sesiones.dueno();
        String slug = crear(dueno, alta("Fonda Doña Mary", "comida"));
        String ruta = NEGOCIOS + "/" + slug + "/modulos/";
        como(dueno).when().get(NEGOCIOS + "/" + slug).then().body("modulos", empty());
        como(dueno).body(Map.of("activo", true)).when().put(ruta + "whatsapp").then().statusCode(200)
                .body("modulos", contains(Modulo.WHATSAPP));
        como(dueno).body(Map.of("activo", true)).when().put(ruta + "agenda").then().statusCode(200)
                .body("modulos", contains(Modulo.AGENDA, Modulo.WHATSAPP)).body("agendaActiva", equalTo(true));
        como(dueno).body(Map.of("activo", false)).when().put(ruta + "whatsapp").then().statusCode(200)
                .body("modulos", contains(Modulo.AGENDA));
        como(dueno).body(Map.of("activo", true)).when().put(ruta + "cohetes").then().statusCode(400);
    }
}
