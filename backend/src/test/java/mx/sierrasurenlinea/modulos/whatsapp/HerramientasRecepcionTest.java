package mx.sierrasurenlinea.modulos.whatsapp;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusMock;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import mx.sierrasurenlinea.plataforma.seguridad.Sesiones;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Clientes;
import mx.sierrasurenlinea.plataforma.citas.CitasPorChat;
import mx.sierrasurenlinea.modulos.agenda.RelojAgenda;
import mx.sierrasurenlinea.plataforma.avisos.Notificador;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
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
    CitasPorChat citas;

    @Inject
    RecepcionistaIA recepcionista;

    private Integer diana;

    @BeforeEach
    void lunes() {
        RelojAgenda.fijar(LocalDateTime.of(2026, 11, 16, 9, 30));
    }

    @AfterEach
    void limpiar() {
        RelojAgenda.real();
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
        assertTrue(servicios.contains("[Cortes] ") && servicios.contains(". Nota: Corte de cabello con lavado."), servicios);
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
    void sinAgendaEnLineaElModeloRecibeElMotivo() {
        String r = contexto.con(new ContextoConversacion.Datos(null, "turamohoy", Clientes.telefonoNuevo()), herramientas::servicios);
        assertEquals("No se pudo: Este negocio no tiene agenda en línea.", r);
    }

    @Test
    void pasarAHumanoPausaElBotYAvisaAlEquipo() throws InterruptedException {
        BlockingQueue<String> avisos = new LinkedBlockingQueue<>();
        QuarkusMock.installMockForType(new Notificador() {
            @Override
            public void avisoAlEquipo(Long negocioId, String titulo, String cuerpo, String etiqueta, String url) {
                avisos.add(negocioId + "|" + titulo + "|" + cuerpo);
            }
        }, Notificador.class);
        String tel = Clientes.telefonoNuevo();
        record Ids(Long negocio, Long conversacion) {
        }
        Ids ids = QuarkusTransaction.requiringNew().call(() -> {
            Negocio n = Negocio.find("slug", SLUG).firstResult();
            WaConversacion c = WaConversacion.obtener(n, "521" + tel, Instant.now());
            c.nombrePerfil = "Lucía";
            return new Ids(n.id, c.id);
        });
        String r = como(tel, ids.conversacion(), () -> herramientas.pasarAHumano("Pregunta por una promoción"));
        assertTrue(r.startsWith("Listo: ya se le avisó al equipo"), r);
        QuarkusTransaction.requiringNew().run(() ->
                assertTrue(WaConversacion.<WaConversacion>findById(ids.conversacion()).atiendeHumano(Instant.now())));

        String aviso = avisos.poll(5, TimeUnit.SECONDS);
        assertEquals(ids.negocio() + "|Estudio Melgarejo: te esperan en WhatsApp|Lucía (" + tel
                + "): Pregunta por una promoción. Contéstale desde el WhatsApp del negocio.", aviso);

        // Sin conversación no se promete nada.
        assertEquals("No se pudo pasar la conversación.", como(tel, null, () -> herramientas.pasarAHumano("x")));
        assertTrue(avisos.isEmpty());
    }

    @Test
    void elMotivoDelAvisoVaCortoYConPunto() {
        assertEquals("Pidió hablar con una persona.", PaseAPersona.recortar("  "));
        assertEquals("¿Hacen domicilio?", PaseAPersona.recortar("¿Hacen\n domicilio?"));
        String largo = PaseAPersona.recortar("a".repeat(500));
        assertEquals(PaseAPersona.MAX_MOTIVO, largo.length());
        assertTrue(largo.endsWith("…"));
    }
}
