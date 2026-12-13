package mx.sierrasurenlinea.modulos.agenda;

import mx.sierrasurenlinea.plataforma.catalogo.model.Producto;
import mx.sierrasurenlinea.plataforma.ordenes.PedidoLinea;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Lo que dura una cita según los servicios elegidos: sin Quarkus ni base. */
class DuracionDeCitaTest {

    private static PedidoLinea servicio(int bloques) {
        Producto p = new Producto();
        p.bloquesCita = bloques;
        PedidoLinea l = new PedidoLinea();
        l.producto = p;
        return l;
    }

    @Test
    void laCitaMasLargaEsDeSeisHoras() {
        assertEquals(24, Agenda.maxBloques(15));
        assertEquals(12, Agenda.maxBloques(30));
        assertEquals(6, Agenda.maxBloques(60));
        assertEquals(1, Agenda.maxBloques(480));
    }

    @Test
    void seSumanLosBloquesDeCadaServicio() {
        // Bloques de 15 min: Set Volumen (3 h) + Laminado de cejas (45 min) = 15 bloques.
        assertEquals(15, Agenda.bloquesDe(List.of(servicio(12), servicio(3)), 15));
    }

    @Test
    void seRecortaASeisHoras() {
        assertEquals(24, Agenda.bloquesDe(List.of(servicio(20), servicio(10)), 15));
        assertEquals(12, Agenda.bloquesDe(List.of(servicio(8), servicio(8)), 30));
    }

    @Test
    void sinServiciosOcupaUnBloque() {
        assertEquals(1, Agenda.bloquesDe(List.of(), 30));
        assertEquals(2, Agenda.bloquesDe(List.of(new PedidoLinea(), new PedidoLinea()), 30));
    }
}
