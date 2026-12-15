package mx.sierrasurenlinea.plataforma.catalogo;

import jakarta.ws.rs.WebApplicationException;
import mx.sierrasurenlinea.plataforma.catalogo.model.RedesSociales;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Lo que el dueño pega de Instagram y Facebook queda limpio y solo de esos sitios. */
class RedesSocialesTest {

    @Test
    void instagramAceptaUsuarioArrobaOEnlace() {
        assertEquals("florgonzalezlash", RedesSociales.instagram("@florgonzalezlash"));
        assertEquals("florgonzalezlash", RedesSociales.instagram("FlorGonzalezLash"));
        assertEquals("florgonzalezlash", RedesSociales.instagram("https://www.instagram.com/florgonzalezlash/?igsh=abc"));
        assertEquals("flor.gonzalez_lash", RedesSociales.instagram("instagram.com/flor.gonzalez_lash"));
        assertNull(RedesSociales.instagram("  "));
        assertThrows(WebApplicationException.class, () -> RedesSociales.instagram("https://evil.com/florgonzalezlash"));
        assertThrows(WebApplicationException.class, () -> RedesSociales.instagram("https://www.instagram.com/reel/DaQ3rZRPi76/"));
        assertThrows(WebApplicationException.class, () -> RedesSociales.instagram("flor gonzalez"));
    }

    @Test
    void facebookSinDatosDeSeguimiento() {
        assertEquals("https://www.facebook.com/florgonzalezlash",
                RedesSociales.facebook("https://www.facebook.com/florgonzalezlash?mibextid=LQQJ4d"));
        assertEquals("https://www.facebook.com/profile.php?id=1000123",
                RedesSociales.facebook("https://m.facebook.com/profile.php?id=1000123&mibextid=x"));
        assertEquals("https://www.facebook.com/florgonzalezlash", RedesSociales.facebook("facebook.com/florgonzalezlash/"));
        assertNull(RedesSociales.facebook(""));
        assertThrows(WebApplicationException.class, () -> RedesSociales.facebook("https://facebook.evil.com/x"));
        assertThrows(WebApplicationException.class, () -> RedesSociales.facebook("javascript:alert(1)"));
    }

    @Test
    void videosSonCodigosSinRepetirYHastaSeis() {
        assertEquals("DaQ3rZRPi76|DKvDU3UP-6k", RedesSociales.videos(List.of(
                "https://www.instagram.com/reel/DaQ3rZRPi76/?igsh=x",
                "https://instagram.com/p/DKvDU3UP-6k/",
                "https://www.instagram.com/florgonzalezlash/reel/DaQ3rZRPi76/", "")));
        assertNull(RedesSociales.videos(List.of()));
        assertThrows(WebApplicationException.class, () -> RedesSociales.videos(List.of("https://youtube.com/shorts/abc")));
        assertThrows(WebApplicationException.class, () -> RedesSociales.videos(
                List.of("p/AAAAA1", "p/AAAAA2", "p/AAAAA3", "p/AAAAA4", "p/AAAAA5", "p/AAAAA6", "p/AAAAA7").stream()
                        .map(x -> "https://www.instagram.com/" + x + "/").toList()));
    }
}
