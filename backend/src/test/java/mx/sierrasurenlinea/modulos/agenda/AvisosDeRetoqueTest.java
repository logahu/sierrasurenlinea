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

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Aviso de retoque por WhatsApp: a los N días de una cita realizada, con botones Apartar / Ahora no. */
@QuarkusTest
class AvisosDeRetoqueTest {

    private static final String SLUG = "estudio-melgarejo";
    private static final String EQUIPO = "/api/admin/negocios/" + SLUG + "/equipo";
    private static final String CONEXION = "/api/admin/negocios/" + SLUG + "/whatsapp";
    private static final String RETOQUES = "/api/admin/agenda/negocios/" + SLUG + "/retoques";
    // Semana del 7 de diciembre: no la usan las otras pruebas de la agenda.
    private static final LocalDateTime LUNES = LocalDateTime.of(2026, 12, 7, 9, 0);

    @Inject
    CitasRecepcion recepcion;

    @Inject
    AvisosDeRetoque avisos;

    @Inject
    CitaDelCliente citas;

    @Inject
    WhatsAppCliente whatsapp;

    private Integer empleada;
    private Long servicio;

    private static RequestSpecification como(String token) {
        return given().auth().oauth2(token).contentType(ContentType.JSON);
    }

    @BeforeEach
    void preparar() {
        RelojAgenda.fijar(LUNES);
        String phoneNumberId = String.valueOf(3_000_000_000_000L + Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000_000L));
        como(Sesiones.dueno()).body(Map.of("phoneNumberId", phoneNumberId, "botActivo", false))
                .when().put(CONEXION).then().statusCode(200);
        empleada = como(Sesiones.dueno()).body(Map.of("nombre", "Rosa Retoques", "telefono", Clientes.telefonoNuevo(),
                        "contrasena", "clave-empleado-1", "especialidades", "Pestañas"))
                .when().post(EQUIPO).then().statusCode(201).extract().path("id");
        servicio = recepcion.servicios(SLUG).get(0).id();
        como(Sesiones.dueno()).body(Map.of("dias", 15)).when().put(RETOQUES + "/" + servicio)
                .then().statusCode(200).body("dias", equalTo(15));
    }

    @AfterEach
    void limpiar() {
        RelojAgenda.real();
        Map<String, Object> sinAviso = new HashMap<>();
        sinAviso.put("dias", null);
        como(Sesiones.dueno()).body(sinAviso).when().put(RETOQUES + "/" + servicio).then().statusCode(200);
        Map<String, Object> c = new HashMap<>();
        c.put("phoneNumberId", null);
        c.put("botActivo", false);
        como(Sesiones.dueno()).body(c).when().put(CONEXION).then().statusCode(200);
        como(Sesiones.dueno()).body(Map.of("nombre", "x", "activo", false)).when().put(EQUIPO + "/" + empleada)
                .then().statusCode(200);
    }

    /** Aparta una cita (con el reloj en LUNES), la marca como realizada y el cliente acepta promociones. */
    private Cita realizada(String tel, String dia, String hora) {
        return realizada(tel, dia, hora, true);
    }

    private Cita realizada(String tel, String dia, String hora, boolean promociones) {
        Cita c = cita(tel, dia, hora);
        QuarkusTransaction.requiringNew().run(() -> {
            Pedido p = Pedido.<Pedido>find("folio", c.folio()).firstResult();
            p.estado = Pedido.ENTREGADO;
            p.cliente.aceptaPromociones = promociones;
        });
        return c;
    }

    private Cita cita(String tel, String dia, String hora) {
        return recepcion.reservar(new Solicitud(SLUG, "521" + tel, "Lucía Retoque", List.of(servicio), dia, hora,
                empleada.longValue(), null, true));
    }

    private List<WhatsAppCliente.Enviado> enviadosA(String tel) {
        return whatsapp.simulados().stream().filter(e -> e.para().equals("52" + tel)).toList();
    }

    @Test
    void alosQuinceDiasSeInvitaUnaVezYElBotonDaElEnlace() {
        String tel = Clientes.telefonoNuevo();
        Cita c = realizada(tel, "2026-12-08", "10:00");

        avisos.enviar(LocalDateTime.of(2026, 12, 22, 11, 0)); // 14 días: aún no
        avisos.enviar(LocalDateTime.of(2026, 12, 23, 8, 0));  // ya toca, pero es muy temprano
        assertTrue(enviadosA(tel).isEmpty());

        avisos.enviar(LocalDateTime.of(2026, 12, 23, 11, 0));
        List<WhatsAppCliente.Enviado> enviados = enviadosA(tel);
        assertEquals(1, enviados.size());
        String texto = enviados.get(0).texto();
        assertTrue(texto.startsWith("[aviso_retoque] Lucía | "), texto);
        assertTrue(texto.contains("CITA:RETOQUE_SI:") && texto.contains("CITA:RETOQUE_NO:")
                && texto.contains("CITA:RETOQUE_BAJA:"), texto);

        avisos.enviar(LocalDateTime.of(2026, 12, 24, 11, 0)); // no se repite
        assertEquals(1, enviadosA(tel).size());

        String token = QuarkusTransaction.requiringNew().call(() ->
                RecordatorioCita.<RecordatorioCita>findById(Pedido.<Pedido>find("folio", c.folio()).firstResult().id).token);
        String respuesta = QuarkusTransaction.requiringNew().call(() -> citas.responder(
                Negocio.<Negocio>find("slug", SLUG).firstResult(), "521" + tel, "CITA:RETOQUE_SI:" + token).orElseThrow());
        assertTrue(respuesta.contains("Aparta tu cita aquí: ") && respuesta.endsWith("/" + SLUG), respuesta);
        QuarkusTransaction.requiringNew().run(() -> assertEquals(RecordatorioCita.APARTAR,
                RecordatorioCita.<RecordatorioCita>findById(Pedido.<Pedido>find("folio", c.folio()).firstResult().id).retoqueRespuesta));

        // «No recibir avisos» apaga su permiso de promociones.
        String baja = QuarkusTransaction.requiringNew().call(() -> citas.responder(
                Negocio.<Negocio>find("slug", SLUG).firstResult(), "521" + tel, "CITA:RETOQUE_BAJA:" + token).orElseThrow());
        assertTrue(baja.startsWith("Listo, ya no te enviaremos avisos"), baja);
        QuarkusTransaction.requiringNew().run(() ->
                assertTrue(!Pedido.<Pedido>find("folio", c.folio()).firstResult().cliente.aceptaPromociones));
    }

    @Test
    void sinPermisoDePromocionesNoSeManda() {
        String tel = Clientes.telefonoNuevo();
        realizada(tel, "2026-12-08", "14:00", false);
        avisos.enviar(LocalDateTime.of(2026, 12, 23, 11, 0));
        assertTrue(enviadosA(tel).isEmpty());
    }

    @Test
    void siYaApartoOtraCitaOElAvisoEsViejoNoSeManda() {
        // Ya tiene otra cita después de la realizada.
        String conCita = Clientes.telefonoNuevo();
        realizada(conCita, "2026-12-08", "12:00");
        cita(conCita, "2026-12-29", "12:00");
        // Su aviso tocaba el 24 y ya pasaron más de 7 días.
        String viejo = Clientes.telefonoNuevo();
        realizada(viejo, "2026-12-09", "12:00");

        avisos.enviar(LocalDateTime.of(2027, 1, 2, 11, 0));
        assertTrue(enviadosA(viejo).isEmpty());
        avisos.enviar(LocalDateTime.of(2026, 12, 23, 11, 0));
        assertTrue(enviadosA(conCita).isEmpty());
    }

    @Test
    void elPanelFijaLosDiasDeRetoqueDeCadaServicio() {
        como(Sesiones.dueno()).when().get(RETOQUES).then().statusCode(200);
        assertTrue(como(Sesiones.dueno()).when().get(RETOQUES).then().extract().jsonPath()
                .<Integer>getList("findAll { it.productoId == " + servicio + " }.dias").contains(15));
        como(Sesiones.dueno()).body(Map.of("dias", 3)).when().put(RETOQUES + "/" + servicio).then().statusCode(400);
        como(Sesiones.dueno()).body(Map.of("dias", 20)).when().put(RETOQUES + "/999999").then().statusCode(404);
    }
}
