package mx.sierrasurenlinea.modulos.agenda;

import jakarta.ws.rs.WebApplicationException;
import mx.sierrasurenlinea.modulos.agenda.AgendaDtos.NuevoBloqueo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pruebas unitarias (sin Quarkus ni base de datos) de las reglas de {@link PanelAgenda}. */
class PanelAgendaTest {

    /** Lunes 16 de noviembre de 2026, 9:30:20. */
    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 11, 16, 9, 30, 20);

    private static void falla(String mensaje, Executable accion) {
        WebApplicationException e = assertThrows(WebApplicationException.class, accion);
        assertEquals(400, e.getResponse().getStatus());
        assertTrue(String.valueOf(e.getResponse().getEntity()).contains(mensaje), () -> e.getResponse().getEntity() + "");
    }

    private static NuevoBloqueo bloqueo(String fecha, String fechaFin, String desde, String hasta) {
        return new NuevoBloqueo(fecha, fechaFin, desde, hasta, null, null, false);
    }

    @Test
    void sinFechaEsHoyYUnaFechaMalEscritaSeRechaza() {
        assertEquals(LocalDate.of(2026, 11, 16), PanelAgenda.fecha(" ", AHORA.toLocalDate()));
        assertEquals(LocalDate.of(2026, 12, 24), PanelAgenda.fecha("2026-12-24", AHORA.toLocalDate()));
        falla("Fecha no válida.", () -> PanelAgenda.fecha("24/12/2026", AHORA.toLocalDate()));
    }

    @Test
    void unBloqueoDeDiasCubreDesdeLaMedianocheHastaElDiaSiguienteAlUltimo() {
        PanelAgenda.Rango r = PanelAgenda.rangoDeBloqueo(bloqueo("2026-12-24", "2026-12-25", null, null), AHORA);
        assertEquals(LocalDateTime.of(2026, 12, 24, 0, 0), r.inicio());
        assertEquals(LocalDateTime.of(2026, 12, 26, 0, 0), r.fin());
    }

    @Test
    void loQueYaPasoSeRecortaAAhoraSinSegundos() {
        PanelAgenda.Rango r = PanelAgenda.rangoDeBloqueo(bloqueo("2026-11-16", null, "08:00", "12:00"), AHORA);
        assertEquals(LocalDateTime.of(2026, 11, 16, 9, 30), r.inicio());
        assertEquals(LocalDateTime.of(2026, 11, 16, 12, 0), r.fin());
    }

    @Test
    void losBloqueosImposiblesSeExplican() {
        falla("La hora final debe ser después de la inicial.",
                () -> PanelAgenda.rangoDeBloqueo(bloqueo("2026-11-20", null, "12:00", "10:00"), AHORA));
        falla("El último día no puede ser antes del primero.",
                () -> PanelAgenda.rangoDeBloqueo(bloqueo("2026-11-20", "2026-11-19", null, null), AHORA));
        falla("Ese horario ya pasó.",
                () -> PanelAgenda.rangoDeBloqueo(bloqueo("2026-11-16", null, "07:00", "08:00"), AHORA));
        falla("Solo se puede bloquear hasta un año adelante.",
                () -> PanelAgenda.rangoDeBloqueo(bloqueo("2027-12-01", null, null, null), AHORA));
        falla("formato 10:00", () -> PanelAgenda.rangoDeBloqueo(bloqueo("2026-11-20", null, "10", "11"), AHORA));
    }

    @Test
    void elHorarioSemanalSeValida() {
        Map<Integer, List<String>> h = new HashMap<>();
        h.put(1, List.of("10:00", "19:00"));
        h.put(7, List.of());
        Map<Integer, HorarioCitas.Turno> dias = PanelAgenda.horario(h, true);
        assertEquals(1, dias.size());
        assertEquals(new HorarioCitas.Turno(LocalTime.of(10, 0), LocalTime.of(19, 0)), dias.get(1));

        falla("Día no válido.", () -> PanelAgenda.horario(Map.of(8, List.of("10:00", "11:00")), false));
        falla("La hora de cierre debe ser después de la de apertura.",
                () -> PanelAgenda.horario(Map.of(2, List.of("19:00", "10:00")), false));
        falla("formato 10:00", () -> PanelAgenda.horario(Map.of(2, List.of("10:00")), false));
        falla("Para activar la agenda abre al menos un día.", () -> PanelAgenda.horario(Map.of(), true));
    }
}
