package mx.sierrasurenlinea.plataforma.catalogo;

import jakarta.ws.rs.WebApplicationException;
import mx.sierrasurenlinea.plataforma.catalogo.model.VideosYoutube;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Lo que el dueño pega de YouTube se guarda como el id del video. */
class VideosYoutubeTest {

    @Test
    void sacaElIdDeCualquierEnlaceDeYoutube() {
        for (String enlace : List.of(
                "https://youtube.com/watch?v=aMSvIW2byac&feature=shared",
                "https://www.youtube.com/watch?si=x&v=aMSvIW2byac",
                "https://m.youtube.com/watch?v=aMSvIW2byac",
                "https://youtu.be/aMSvIW2byac?si=abc",
                "https://www.youtube.com/embed/aMSvIW2byac",
                " aMSvIW2byac ")) {
            assertEquals("aMSvIW2byac", VideosYoutube.id(enlace, "Video"), enlace);
        }
        assertEquals("JLoxk6vEe-0", VideosYoutube.id("https://youtube.com/shorts/JLoxk6vEe-0?si=w0pi6cyfD0N2y7KW", "Video"));
        assertNull(VideosYoutube.id("  ", "Video"));
    }

    @Test
    void rechazaOtrosSitiosYEnlacesSinVideo() {
        for (String malo : List.of("https://vimeo.com/123456789", "https://youtube.com.evil.mx/watch?v=aMSvIW2byac",
                "https://www.youtube.com/@SuperTapiceria", "javascript:alert(1)", "https://youtu.be/corto")) {
            assertThrows(WebApplicationException.class, () -> VideosYoutube.id(malo, "Video"), malo);
        }
    }

    @Test
    void listaSinRepetidosYFragmentoValido() {
        assertEquals("JLoxk6vEe-0|aMSvIW2byac", VideosYoutube.lista(List.of(
                "https://youtube.com/shorts/JLoxk6vEe-0", "", "https://youtu.be/aMSvIW2byac", "JLoxk6vEe-0")));
        assertNull(VideosYoutube.lista(List.of()));
        VideosYoutube.validarFragmento(21, 31);
        VideosYoutube.validarFragmento(null, null);
        assertThrows(WebApplicationException.class, () -> VideosYoutube.validarFragmento(31, 21));
        assertThrows(WebApplicationException.class, () -> VideosYoutube.validarFragmento(0, 45));
        assertThrows(WebApplicationException.class, () -> VideosYoutube.validarFragmento(5, null));
    }
}
