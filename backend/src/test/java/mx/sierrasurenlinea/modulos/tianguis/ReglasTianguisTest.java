package mx.sierrasurenlinea.modulos.tianguis;

import jakarta.ws.rs.WebApplicationException;
import mx.sierrasurenlinea.modulos.tianguis.AnuncioTianguis.Estado;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.Gestion;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pruebas unitarias (sin Quarkus ni base de datos) del catálogo y de la gestión del vendedor. */
class ReglasTianguisTest {

    // ------------------------------------------------------------------ Catálogo

    @Test
    void losVendidosYLosSinPrecioVanAlFinalSegunElOrden() {
        assertEquals("a.fechaPublicacion desc", CatalogoTianguis.orden("recientes"));
        assertTrue(CatalogoTianguis.orden("precioAsc").startsWith("case when a.precio is null then 1 else 0 end, a.precio asc"));
        assertTrue(CatalogoTianguis.orden("precioDesc").contains("a.precio desc"));
        WebApplicationException e = assertThrows(WebApplicationException.class, () -> CatalogoTianguis.orden("caros"));
        assertEquals(400, e.getResponse().getStatus());
    }

    @Test
    void laPaginaTieneEntre1Y24Anuncios() {
        assertEquals(1, CatalogoTianguis.tamano(0));
        assertEquals(10, CatalogoTianguis.tamano(10));
        assertEquals(24, CatalogoTianguis.tamano(500));
        assertEquals(0, CatalogoTianguis.paginas(0, 24));
        assertEquals(1, CatalogoTianguis.paginas(24, 24));
        assertEquals(2, CatalogoTianguis.paginas(25, 24));
    }

    // ------------------------------------------------------------------ Gestión del vendedor

    private static AnuncioTianguis anuncio(Estado estado, CategoriaTianguis.Tipo tipo) {
        CategoriaTianguis c = new CategoriaTianguis();
        c.slug = "celulares";
        c.nombre = "Celulares";
        c.tipo = tipo;
        VendedorTianguis v = new VendedorTianguis();
        v.nombre = "Paco";
        v.whatsapp = "9511234567";
        AnuncioTianguis a = new AnuncioTianguis();
        a.id = 5L;
        a.titulo = "Moto G";
        a.categoria = c;
        a.vendedor = v;
        a.estado = estado;
        a.fechaVencimiento = Tianguis.ahora().plusDays(10);
        return a;
    }

    @Test
    void publicadoSePuedePausarRenovarYMarcarVendido() {
        Gestion g = PublicacionesTianguis.gestionDe(anuncio(Estado.PUBLICADO, CategoriaTianguis.Tipo.ARTICULO));
        assertEquals("PUBLICADO", g.estado());
        assertTrue(g.puedePausar());
        assertTrue(g.puedeRenovar());
        assertTrue(g.puedeMarcarVendido());
        assertFalse(g.puedeReanudar());
    }

    @Test
    void publicadoConFechaPasadaSeVeVencidoYSoloSeRenueva() {
        AnuncioTianguis a = anuncio(Estado.PUBLICADO, CategoriaTianguis.Tipo.ARTICULO);
        a.fechaVencimiento = LocalDateTime.of(2020, 1, 1, 0, 0);
        Gestion g = PublicacionesTianguis.gestionDe(a);
        assertEquals("VENCIDO", g.estado());
        assertFalse(g.puedePausar());
        assertTrue(g.puedeRenovar());
    }

    @Test
    void soloElVendedorReanudaLoQueElPauso() {
        AnuncioTianguis a = anuncio(Estado.PAUSADO, CategoriaTianguis.Tipo.ARTICULO);
        a.pausadoPor = AnuncioTianguis.POR_VENDEDOR;
        assertTrue(PublicacionesTianguis.gestionDe(a).puedeReanudar());
        a.pausadoPor = AnuncioTianguis.POR_REPORTES;
        assertFalse(PublicacionesTianguis.gestionDe(a).puedeReanudar());
    }

    @Test
    void lasRenovacionesTienenTope() {
        AnuncioTianguis a = anuncio(Estado.PUBLICADO, CategoriaTianguis.Tipo.ARTICULO);
        a.renovaciones = Tianguis.MAX_RENOVACIONES;
        Gestion g = PublicacionesTianguis.gestionDe(a);
        assertFalse(g.puedeRenovar());
        assertEquals(0, g.renovacionesRestantes());
    }

    @Test
    void unServicioNoSeMarcaComoVendido() {
        assertFalse(PublicacionesTianguis.gestionDe(anuncio(Estado.PUBLICADO, CategoriaTianguis.Tipo.SERVICIO))
                .puedeMarcarVendido());
    }

    @Test
    void unVendedorBloqueadoNoPuedeHacerNada() {
        AnuncioTianguis a = anuncio(Estado.PUBLICADO, CategoriaTianguis.Tipo.ARTICULO);
        a.vendedor.bloqueado = true;
        Gestion g = PublicacionesTianguis.gestionDe(a);
        assertTrue(g.vendedorBloqueado());
        assertFalse(g.puedeEditar() || g.puedePausar() || g.puedeRenovar() || g.puedeMarcarVendido());
    }
}
