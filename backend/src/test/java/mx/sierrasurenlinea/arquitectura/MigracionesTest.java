package mx.sierrasurenlinea.arquitectura;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Paso 7 del refactor: los negocios se dan de alta desde el panel. Las migraciones nuevas solo
 * cambian el esquema; ninguna después de V51 puede insertar negocios.
 */
class MigracionesTest {

    /** Última migración que todavía daba de alta negocios (ya aplicadas en Neon, no se tocan). */
    private static final int ULTIMA_CON_ALTAS = 51;
    private static final Pattern VERSION = Pattern.compile("V(\\d+)__.*\\.sql");
    private static final Pattern ALTA = Pattern.compile("insert\\s+into\\s+negocio\\s*\\(", Pattern.CASE_INSENSITIVE);

    @Test
    void lasMigracionesNuevasNoDanDeAltaNegocios() throws IOException {
        try (Stream<Path> archivos = Files.list(Path.of("src/main/resources/db/migration"))) {
            List<String> conAltas = archivos.filter(p -> {
                Matcher m = VERSION.matcher(p.getFileName().toString());
                return m.matches() && Integer.parseInt(m.group(1)) > ULTIMA_CON_ALTAS;
            }).filter(p -> {
                try {
                    return ALTA.matcher(Files.readString(p)).find();
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }).map(p -> p.getFileName().toString()).sorted().toList();
            assertEquals(List.of(), conAltas, "Da de alta el negocio desde el panel (Mis negocios → Nuevo negocio)");
        }
    }
}
