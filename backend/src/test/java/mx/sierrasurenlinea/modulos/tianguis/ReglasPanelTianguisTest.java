package mx.sierrasurenlinea.modulos.tianguis;

import jakarta.ws.rs.WebApplicationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Pruebas unitarias (sin Quarkus ni base de datos) del panel del tianguis. */
class ReglasPanelTianguisTest {

    @Test
    void losEstadosSeAceptanSinImportarMayusculas() {
        assertEquals(AnuncioTianguis.Estado.PUBLICADO, ModeracionTianguis.estado(" publicado "));
        WebApplicationException e = assertThrows(WebApplicationException.class, () -> ModeracionTianguis.estado("borrado"));
        assertEquals(400, e.getResponse().getStatus());
    }

    @Test
    void losPendientesSeAtiendenDelMasViejoAlMasNuevo() {
        assertEquals("a.actualizado asc", ModeracionTianguis.orden("pendiente"));
        assertEquals("a.actualizado desc", ModeracionTianguis.orden("PUBLICADO"));
        assertEquals("a.actualizado desc", ModeracionTianguis.orden(null));
    }

    @Test
    void sinModalidadEsClasificadoYSinTipoEsArticulo() {
        assertEquals(AnuncioTianguis.Modalidad.CLASIFICADO, ModeracionTianguis.modalidad(null));
        assertEquals(CategoriaTianguis.Tipo.ARTICULO, PadronTianguis.tipo(" "));
        assertEquals(CategoriaTianguis.Tipo.SERVICIO, PadronTianguis.tipo("servicio"));
        assertThrows(WebApplicationException.class, () -> ModeracionTianguis.modalidad("subasta"));
        assertThrows(WebApplicationException.class, () -> PadronTianguis.tipo("rifa"));
    }
}
