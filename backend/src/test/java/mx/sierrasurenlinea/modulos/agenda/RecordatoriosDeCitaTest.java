package mx.sierrasurenlinea.modulos.agenda;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;
import mx.sierrasurenlinea.modulos.agenda.CitasRecepcion.Cita;
import mx.sierrasurenlinea.modulos.agenda.CitasRecepcion.Solicitud;
import mx.sierrasurenlinea.modulos.whatsapp.WhatsAppCliente;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Recordatorio de cita por WhatsApp con botones, y la página pública de la cita (/cita/:token). */
@QuarkusTest
class RecordatoriosDeCitaTest {

    private static final String SLUG = "estudio-melgarejo";
    private static final String EQUIPO = "/api/admin/negocios/" + SLUG + "/equipo";
    private static final String CONEXION = "/api/admin/negocios/" + SLUG + "/whatsapp";
    // Lunes y martes de una semana que no usan las otras pruebas de la agenda.
    private static final LocalDateTime LUNES = LocalDateTime.of(2026, 11, 30, 9, 0);
    private static final String MARTES = "2026-12-01";

    @Inject
    CitasRecepcion recepcion;

    @Inject
    RecordatoriosDeCita recordatorios;

    @Inject
    CitaDelCliente citas;

    @Inject
    WhatsAppCliente whatsapp;

    private Integer empleada;
    private String phoneNumberId;

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    @BeforeEach
    void preparar() {
        RelojAgenda.fijar(LUNES);
        phoneNumberId = String.valueOf(2_000_000_000_000L + Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000_000L));
        // Recepcionista apagada: los botones del recordatorio se contestan igual.
        como(Sesiones.dueno()).body(Map.of("phoneNumberId", phoneNumberId, "botActivo", false))
                .when().put(CONEXION).then().statusCode(200);
        empleada = como(Sesiones.dueno()).body(Map.of("nombre", "Rosa Recordatorios", "telefono", Clientes.telefonoNuevo(),
                        "contrasena", "clave-empleado-1", "especialidades", "Pestañas"))
                .when().post(EQUIPO).then().statusCode(201).extract().path("id");
        recordatoriosPrendidos(true);
    }

    @AfterEach
    void limpiar() {
        recordatoriosPrendidos(false);
        RelojAgenda.real();
        Map<String, Object> c = new HashMap<>();
        c.put("phoneNumberId", null);
        c.put("botActivo", false);
        como(Sesiones.dueno()).body(c).when().put(CONEXION).then().statusCode(200);
        if (empleada != null) {
            como(Sesiones.dueno()).body(Map.of("nombre", "x", "activo", false)).when().put(EQUIPO + "/" + empleada)
                    .then().statusCode(200);
        }
    }

    private static void recordatoriosPrendidos(boolean si) {
        QuarkusTransaction.requiringNew().run(() -> {
            AgendaConfig cfg = AgendaConfig.de(Negocio.<Negocio>find("slug", SLUG).firstResult());
            cfg.recordatorios = si;
            if (!cfg.isPersistent()) {
                cfg.persist();
            }
        });
    }

    /** Aparta una cita el martes a esa hora, como si se hubiera hecho hace dos días. */
    private Cita citaDel(String tel, String hora) {
        Long servicio = recepcion.servicios(SLUG).get(0).id();
        Cita c = recepcion.reservar(new Solicitud(SLUG, "521" + tel, "Lucía Pestañas", List.of(servicio), MARTES, hora,
                empleada.longValue(), null, true));
        QuarkusTransaction.requiringNew().run(() -> Pedido.<Pedido>find("folio", c.folio()).firstResult().creado =
                LUNES.minusDays(2).atZone(Agenda.ZONA).toInstant());
        return c;
    }

    private static String tokenDe(String folio) {
        return QuarkusTransaction.requiringNew().call(() -> {
            Pedido p = Pedido.find("folio", folio).firstResult();
            return RecordatorioCita.<RecordatorioCita>findById(p.id).token;
        });
    }

    private List<WhatsAppCliente.Enviado> enviadosA(String tel) {
        return whatsapp.simulados().stream().filter(e -> e.para().equals("52" + tel)).toList();
    }

    @Test
    void unDiaAntesSeMandaUnaVezConSusTresBotones() {
        String tel = Clientes.telefonoNuevo();
        Cita cita = citaDel(tel, "10:00");

        // Lunes 9:00: la cita es en 25 h, todavía no.
        recordatorios.enviar(LUNES);
        assertTrue(enviadosA(tel).isEmpty());

        // Lunes 11:00: faltan 23 h; se manda con los tres botones.
        recordatorios.enviar(LUNES.plusHours(2));
        List<WhatsAppCliente.Enviado> enviados = enviadosA(tel);
        assertEquals(1, enviados.size());
        String token = tokenDe(cita.folio());
        String texto = enviados.get(0).texto();
        assertTrue(texto.startsWith("[recordatorio_cita] Lucía | "), texto);
        assertTrue(texto.contains("CITA:CONFIRMAR:" + token) && texto.contains("CITA:CAMBIAR:" + token)
                && texto.contains("CITA:CANCELAR:" + token), texto);

        // La siguiente corrida no lo repite.
        recordatorios.enviar(LUNES.plusHours(3));
        assertEquals(1, enviadosA(tel).size());
    }

    @Test
    void unaCitaApartadaHacePocoNoSeRecuerda() {
        String tel = Clientes.telefonoNuevo();
        Cita cita = citaDel(tel, "11:00");
        QuarkusTransaction.requiringNew().run(() -> Pedido.<Pedido>find("folio", cita.folio()).firstResult().creado =
                LUNES.plusHours(1).atZone(Agenda.ZONA).toInstant());
        recordatorios.enviar(LUNES.plusHours(2));
        assertTrue(enviadosA(tel).isEmpty());
    }

    @Test
    void conElBotonDeWhatsAppElClienteConfirma() {
        String tel = Clientes.telefonoNuevo();
        Cita cita = citaDel(tel, "12:00");
        recordatorios.enviar(LUNES.plusHours(4));
        String token = tokenDe(cita.folio());

        assertEquals(200, webhook(boton("521" + tel, "Confirmar", "CITA:CONFIRMAR:" + token)));
        esperar(() -> enviadosA(tel).size() == 2);
        String respuesta = enviadosA(tel).get(1).texto();
        assertTrue(respuesta.contains("quedó confirmada"), respuesta);

        given().when().get("/api/citas/" + token).then().statusCode(200)
                .body("respuesta", equalTo("CONFIRMADA")).body("situacion", equalTo("ACTIVA"))
                .body("negocioSlug", equalTo(SLUG)).body("bloques", equalTo(1));

        // El botón de la cita de otra persona no hace nada.
        String ajeno = QuarkusTransaction.requiringNew().call(() -> citas.responder(
                Negocio.<Negocio>find("slug", SLUG).firstResult(), "521" + Clientes.telefonoNuevo(),
                "CITA:CANCELAR:" + token).orElseThrow());
        assertEquals("No encontré esa cita a tu nombre.", ajeno);
        given().when().get("/api/citas/" + token).then().body("situacion", equalTo("ACTIVA"));
    }

    @Test
    void enLaPaginaDeLaCitaSeCambiaElHorarioYSeCancela() {
        String tel = Clientes.telefonoNuevo();
        Cita cita = citaDel(tel, "13:00");
        recordatorios.enviar(LUNES.plusHours(5));
        String token = tokenDe(cita.folio());

        given().contentType(ContentType.JSON).body(Map.of("fecha", MARTES, "hora", "15:00", "empleadoId", empleada))
                .when().put("/api/citas/" + token + "/horario").then().statusCode(200)
                .body("cuando", containsString("15:00")).body("respuesta", equalTo("CAMBIO"));
        QuarkusTransaction.requiringNew().run(() -> {
            Pedido p = Pedido.find("folio", cita.folio()).firstResult();
            assertEquals(15, p.citaInicio.getHour());
            assertEquals(1, CitaBloque.count("pedido", p));
        });

        given().when().post("/api/citas/" + token + "/cancelacion").then().statusCode(200)
                .body("situacion", equalTo("CANCELADA")).body("puedeCambiar", equalTo(false));
        QuarkusTransaction.requiringNew().run(() -> {
            Pedido p = Pedido.find("folio", cita.folio()).firstResult();
            assertEquals(Pedido.CANCELADO, p.estado);
            assertEquals(0, CitaBloque.count("pedido", p)); // la hora quedó libre
        });
        given().when().post("/api/citas/" + token + "/cancelacion").then().statusCode(409);
        given().when().get("/api/citas/no-existe").then().statusCode(404);
    }

    // ------------------------------------------------------------------ apoyo

    private String boton(String waId, String texto, String payload) {
        return """
                {"object":"whatsapp_business_account","entry":[{"id":"1696325115279722","changes":[{"value":{
                  "messaging_product":"whatsapp",
                  "metadata":{"display_phone_number":"15551739508","phone_number_id":"%s"},
                  "contacts":[{"profile":{"name":"Lucía"},"wa_id":"%s"}],
                  "messages":[{"from":"%s","id":"wamid.%s","timestamp":"1795842497","type":"button",
                    "button":{"text":"%s","payload":"%s"}}]
                },"field":"messages"}]}]}
                """.formatted(phoneNumberId, waId, waId, UUID.randomUUID(), texto, payload);
    }

    private static int webhook(String cuerpo) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec("secreto-de-prueba".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String firma = "sha256=" + java.util.HexFormat.of().formatHex(mac.doFinal(cuerpo.getBytes(StandardCharsets.UTF_8)));
            return given().header("X-Hub-Signature-256", firma).contentType(ContentType.JSON)
                    .body(cuerpo.getBytes(StandardCharsets.UTF_8)).when().post("/api/whatsapp/webhook")
                    .then().extract().statusCode();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void esperar(BooleanSupplier condicion) {
        long limite = System.currentTimeMillis() + 5000;
        while (!condicion.getAsBoolean()) {
            if (System.currentTimeMillis() > limite) {
                throw new AssertionError("No pasó en 5 s");
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }
}
