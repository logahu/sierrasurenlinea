package mx.sierrasurenlinea.plataforma.fotos;

import java.util.List;

/**
 * Dónde se usa una foto subida al sitio. El panel de Fotos junta las respuestas de todos los
 * beans que implementan esta interfaz (núcleo y módulos); una foto sin usos se puede borrar.
 * Un módulo que guarde URLs de fotos DEBE implementarla, o sus fotos aparecerán como sin usar.
 */
public interface UsosDeFoto {

    /** Descripciones de cada uso, p. ej. {@code "Anuncio: Buen Fin"}; vacío si no la usa. */
    List<String> usos(String url);

    /** Orden en que se muestran los usos (menor primero). */
    default int orden() {
        return 100;
    }
}
