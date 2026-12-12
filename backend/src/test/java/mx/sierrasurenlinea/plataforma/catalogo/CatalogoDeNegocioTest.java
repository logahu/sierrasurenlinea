package mx.sierrasurenlinea.plataforma.catalogo;

import jakarta.ws.rs.WebApplicationException;
import mx.sierrasurenlinea.plataforma.catalogo.dto.CatalogoAdminDtos;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Pruebas unitarias (sin Quarkus ni base de datos) del catálogo en el panel. */
class CatalogoDeNegocioTest {

    @Test
    void lasCaracteristicasSeGuardanUnidasConBarraYSeLeenIgual() {
        String unido = CatalogoDeNegocio.unir(Arrays.asList(" 12 rosas ", null, "", "Papel | coreano"));
        assertEquals("12 rosas|Papel / coreano", unido);
        assertEquals(List.of("12 rosas", "Papel / coreano"), CatalogoAdminDtos.separar(unido));
        assertNull(CatalogoDeNegocio.unir(List.of(" ", "")));
        assertNull(CatalogoDeNegocio.unir(null));
        assertEquals(List.of(), CatalogoAdminDtos.separar(null));
    }

    @Test
    void lasCaracteristicasTienenTope() {
        WebApplicationException e = assertThrows(WebApplicationException.class,
                () -> CatalogoDeNegocio.unir(List.of("x".repeat(300), "y".repeat(300))));
        assertEquals(400, e.getResponse().getStatus());
    }

    @Test
    void elSlugNoLlevaAcentosNiSignosYSeCorta() {
        assertEquals("arreglos-de-temporada", CatalogoDeNegocio.slug("Arreglos de Temporada"));
        assertEquals("nino-feliz", CatalogoDeNegocio.slug("Niño feliz"));
        assertEquals("categoria", CatalogoDeNegocio.slug("¡¡!!"));
        assertEquals(50, CatalogoDeNegocio.slug("a".repeat(80)).length());
    }
}
