package mx.turamohoy.agenda;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import mx.turamohoy.admin.Sesiones;
import mx.turamohoy.catalogo.model.Negocio;
import mx.turamohoy.clientes.Clientes;
import mx.turamohoy.recepcion.CitasRecepcion;
import mx.turamohoy.recepcion.ContextoConversacion;
import mx.turamohoy.recepcion.HerramientasRecepcion;
import mx.turamohoy.whatsapp.RecepcionistaIA;
import mx.turamohoy.whatsapp.WaConversacion;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Las herramientas de la recepcionista IA (fase 3), sin llamar a Anthropic: el negocio y el teléfono salen del contexto. */
@QuarkusTest
class HerramientasRecepcionTest {

    private static final String SLUG = "estudio-melgarejo";
    private static final String EQUIPO = "/api/admin/negocios/" + SLUG + "/equipo";
    // Jueves, lejos de las fechas de AgendaTest (16) y CitasRecepcionTest (25).
    private static final String DIA = "2026-11-26";

    @Inject
    HerramientasRecepcion herramientas;

    @Inject
    ContextoConversacion contexto;

    @Inject
    CitasRecepcion citas;

    @Inject
    RecepcionistaIA recepcionista;

    private Integer diana;

    @BeforeEach
    void lunes() {
        Agenda.reloj = Clock.fixed(LocalDateTime.of(2026, 11, 16, 9, 30).atZone(Agenda.ZONA).toInstant(), Agenda.ZONA);
    }

    @AfterEach
    void limpiar() {
        Agenda.reloj = Clock.system(Agenda.ZONA);
        if (diana != null) {
            given().auth().oauth2(Sesiones.dueno()).contentType(ContentType.JSON)
                    .body(Map.of("nombre", "x", "activo", false)).when().put(EQUIPO + "/" + diana).then().statusCode(200);
        }
    }

    private String como(String telefono, Long conversacionId, java.util.function.Supplier<String> accion) {
        return contexto.con(new ContextoConversacion.Datos(conversacionId, SLUG, telefono), accion);
    }

    @Test
    void sinConversacionActivaNoHaceNada() {
        assertEquals("Error: no hay conversación activa.", herramientas.servicios());
        assertTrue(contexto.actual().isEmpty());
    }

    @Test
    void enLasPruebasLaRecepcionistaNoUsaIA() {
        assertFalse(recepcionista.conIA(), "Con %test.sierrasur.recepcionista.modo=eco nunca se llama a Anthropic");
    }

    @Test
    void agendaConsultaYCancelaSoloParaElTelefonoDeLaConversacion() {
        diana = given().auth().oauth2(Sesiones.dueno()).contentType(ContentType.JSON)
                .body(Map.of("nombre", "Diana Recepción", "telefono", Clientes.telefonoNuevo(),
                        "contrasena", "clave-empleado-1", "especialidades", "Uñas"))
                .when().post(EQUIPO).then().statusCode(201).extract().path("id");
        String tel = Clientes.telefonoNuevo();
        Long servicio = citas.servicios(SLUG).get(0).id();

        String servicios = como(tel, null, herramientas::servicios);
        assertTrue(servicios.contains("id " + servicio + ":") && servicios.contains("(1 h)"), servicios);
        String profesionales = como(tel, null, herramientas::profesionales);
        assertTrue(profesionales.contains("id " + diana + ": Diana Recepción (Uñas)"), profesionales);

        String horarios = como(tel, null, () -> herramientas.horariosDisponibles(List.of(servicio), DIA, 1, diana.longValue()));
        assertTrue(horarios.startsWith("La cita dura 1 h."), horarios);
        assertTrue(horarios.contains("(" + DIA + "): ") && horarios.contains("10:00 (Diana Recepción)"), horarios);

        // Sin aceptar el aviso de privacidad no aparta; el modelo recibe el motivo.
        String sinAviso = como(tel, null, () -> herramientas.apartarCita(List.of(servicio), DIA, "10:00", diana.longValue(),
                "Lucía Pérez", null, false));
        assertTrue(sinAviso.startsWith("No se pudo: Antes de apartar"), sinAviso);

        String apartada = como(tel, null, () -> herramientas.apartarCita(List.of(servicio), DIA, "10:00", diana.longValue(),
                "Lucía Pérez", "Primera vez", true));
        assertTrue(apartada.startsWith("Cita apartada. Folio ") && apartada.contains("10:00 a 11:00 con Diana Recepción"), apartada);
        Matcher m = Pattern.compile("Folio (\\S+)\\.").matcher(apartada);
        assertTrue(m.find(), apartada);
        String folio = m.group(1);

        // La misma hora ya no se puede; y ya no se ofrece.
        String otraVez = como(tel, null, () -> herramientas.apartarCita(List.of(servicio), DIA, "10:00", diana.longValue(),
                "Lucía Pérez", null, true));
        assertTrue(otraVez.startsWith("No se pudo: Ese horario se acaba de ocupar"), otraVez);
        assertFalse(como(tel, null, () -> herramientas.horariosDisponibles(List.of(servicio), DIA, 1, diana.longValue()))
                .contains("10:00 (Diana"));

        assertTrue(como(tel, null, herramientas::misCitas).contains("Folio " + folio), "Sus citas");
        // Otro teléfono no ve ni cancela la cita.
        String otro = Clientes.telefonoNuevo();
        assertEquals("El cliente no tiene citas próximas.", como(otro, null, herramientas::misCitas));
        assertTrue(como(otro, null, () -> herramientas.cancelarCita(folio)).startsWith("No se pudo: No encontré esa cita"));

        assertEquals("Cita " + folio + " cancelada; el horario quedó libre.", como(tel, null, () -> herramientas.cancelarCita(folio)));
        assertTrue(como(tel, null, () -> herramientas.horariosDisponibles(List.of(servicio), DIA, 1, diana.longValue()))
                .contains("10:00 (Diana Recepción)"));
    }

    @Test
    void pasarAHumanoPausaElBotEnEsaConversacion() {
        String tel = Clientes.telefonoNuevo();
        Long id = QuarkusTransaction.requiringNew().call(() -> {
            Negocio n = Negocio.find("slug", SLUG).firstResult();
            return WaConversacion.obtener(n, "521" + tel, Instant.now()).id;
        });
        String r = como(tel, id, () -> herramientas.pasarAHumano("Pregunta por una promoción"));
        assertTrue(r.startsWith("Listo: el equipo del negocio atenderá"), r);
        QuarkusTransaction.requiringNew().run(() ->
                assertTrue(WaConversacion.<WaConversacion>findById(id).atiendeHumano(Instant.now())));
    }
}
