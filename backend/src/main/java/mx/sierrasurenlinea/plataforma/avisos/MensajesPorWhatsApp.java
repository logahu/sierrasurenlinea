package mx.sierrasurenlinea.plataforma.avisos;

import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;

import java.util.List;

/**
 * Mensajes de plantilla de WhatsApp desde el número del negocio (p. ej. el recordatorio de una
 * cita). Lo implementa el módulo de WhatsApp; sin él, {@link SinWhatsApp} no envía nada.
 *
 * <p>Meta aprueba cada plantilla antes de usarla; se puede enviar fuera de la ventana de 24 h y la
 * cobra siempre. Los botones son de respuesta rápida: cuando el cliente toca uno, el payload le llega
 * al módulo que lo envió por {@link BotonesDelCliente}.
 */
public interface MensajesPorWhatsApp {

    /**
     * @param telefono   del cliente, a 10 dígitos
     * @param parametros los {{1}}, {{2}}… del cuerpo de la plantilla, en orden
     * @param botones    el payload de cada botón de respuesta rápida, en orden
     * @return true si se envió; false si el negocio no tiene WhatsApp conectado o Meta lo rechazó
     */
    boolean plantilla(Negocio n, String telefono, String plantilla, List<String> parametros, List<String> botones);
}
