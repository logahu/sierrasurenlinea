package mx.sierrasurenlinea.plataforma.catalogo.dto;

import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.catalogo.model.TipoNegocio;

/** Un negocio como lo ve el panel: con lo público y además si está visible y cuántos productos tiene. */
public record NegocioAdminDto(
        Long id,
        String slug,
        String nombre,
        String eslogan,
        String descripcion,
        TipoNegocio tipo,
        String colorPrimario,
        String portadaUrl,
        String whatsapp,
        String telefono,
        String direccion,
        String horario,
        /** Ubicación: si tiene local, colonia, referencias y pin (cuando es solo en línea, van vacíos en lo público). */
        boolean atencionEnLocal,
        String colonia,
        String referencias,
        java.math.BigDecimal lat,
        java.math.BigDecimal lng,
        String googleMapsUrl,
        String googleResenasUrl,
        String videoPresentacion,
        Integer videoInicio,
        Integer videoFin,
        java.util.List<String> videosProceso,
        /** Redes: usuario de Instagram, página de Facebook y códigos de videos de Instagram. */
        String instagram,
        String facebook,
        java.util.List<String> videosInstagram,
        /** Fotos del carrusel de su página. */
        java.util.List<String> galeria,
        boolean soloMayoresEdad,
        /** true solo si es público (se conserva para compatibilidad). */
        boolean visible,
        /** PUBLICO, PRUEBAS u OCULTO. */
        String estado,
        boolean visibleApp,
        Integer topeAdelanto,
        int orden,
        long productosActivos,
        String encargado,
        /** COMPRA, RENTA, CITA, COTIZA, INFORMES o null (Encarguitos). */
        String modoPedido,
        /** Citas con horarios libres. */
        boolean agendaActiva,
        /** Slug de su giro (su calle en la portada). */
        String giro,
        /** Minutos de cada bloque de la agenda (los servicios ocupan 1 o más). */
        int minutosCita,
        /** Módulos prendidos (agenda, whatsapp, taxis…), para armar el menú del panel. */
        java.util.List<String> modulos,
        /** Cómo lo contactan sus clientes (FormaDeAtencion): junta tipo y modo de pedido. */
        String forma) {

    public static NegocioAdminDto de(Negocio n, long productosActivos, String encargado, int minutosCita) {
        return new NegocioAdminDto(n.id, n.slug, n.nombre, n.eslogan, n.descripcion, n.tipo,
                n.colorPrimario, n.portadaUrl, n.whatsapp, n.telefono, n.direccion, n.horario,
                n.atencionEnLocal, n.colonia, n.referencias, n.lat, n.lng,
                n.googleMapsUrl, n.googleResenasUrl,
                n.videoPresentacion, n.videoInicio, n.videoFin,
                mx.sierrasurenlinea.plataforma.catalogo.model.VideosYoutube.separar(n.videosProceso),
                n.instagram, n.facebook, mx.sierrasurenlinea.plataforma.catalogo.model.RedesSociales.separar(n.videosInstagram),
                mx.sierrasurenlinea.plataforma.catalogo.model.RedesSociales.separar(n.galeria), n.soloMayoresEdad, n.publico(), n.estado, n.visibleApp, n.topeAdelanto, n.orden, productosActivos, encargado,
                n.modoPedido(), n.tieneModulo(Modulo.AGENDA), n.giro == null ? null : n.giro.slug,
                minutosCita, n.modulosActivos(),
                mx.sierrasurenlinea.plataforma.catalogo.model.FormaDeAtencion.deNegocio(n).name());
    }
}
