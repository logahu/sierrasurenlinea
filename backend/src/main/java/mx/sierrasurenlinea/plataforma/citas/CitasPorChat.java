package mx.sierrasurenlinea.plataforma.citas;

import java.math.BigDecimal;
import java.util.List;

/**
 * La agenda de un negocio vista desde un chat: servicios, horarios libres, apartar, consultar y cancelar
 * citas con solo el teléfono del cliente. La implementa el módulo de agenda y la usa la recepcionista de
 * WhatsApp, así ninguno de los dos módulos conoce al otro.
 *
 * <p>Los errores son {@code WebApplicationException} con un mensaje listo para leerse al cliente
 * («Ese horario se acaba de ocupar. Elige otro.»); si el negocio no tiene agenda en línea, 404.
 */
public interface CitasPorChat {

    /**
     * Un servicio que se puede agendar, con lo que dura. {@code descripcion} (puede ser null) suele aclarar el
     * precio: «Corto», «extra», «con pigmento $250».
     */
    record Servicio(Long id, String nombre, String categoria, String descripcion, BigDecimal precio,
                    String unidadPrecio, int minutos) {
    }

    /** Quién atiende (para que el cliente elija), sin datos privados. */
    record Profesional(Long id, String nombre, String especialidades) {
    }

    /** Una hora libre y los ids de quienes pueden atender. */
    record Horario(String hora, List<Long> libres) {
    }

    /** {@code aviso}: por qué está cerrado ese día (p. ej. «Día de Muertos»), si lo cerró el encargado. */
    record Dia(String fecha, String nombre, boolean abierto, List<Horario> horarios, String aviso) {
    }

    /** Horarios libres para una cita con estos servicios. */
    record Disponibilidad(int duracionMinutos, List<Dia> dias) {
    }

    /**
     * Lo que pide el cliente en el chat.
     *
     * @param telefono          como llega de WhatsApp (521XXXXXXXXXX, +52…, 10 dígitos)
     * @param aceptoPrivacidad  si ya aceptó el aviso de privacidad en el chat (obligatorio la primera vez)
     * @param empleadoId        con quién; null = cualquiera
     */
    record Solicitud(String negocio, String telefono, String nombre, List<Long> servicios,
                     String fecha, String hora, Long empleadoId, String notas, boolean aceptoPrivacidad) {
    }

    /** Una cita del cliente. {@code cuando}: «Martes 17 de noviembre, 11:00 a 12:00 con Ana». */
    record Cita(Long id, String folio, String servicios, String cuando, String estado) {
    }

    /** Servicios del negocio que se pueden agendar. */
    List<Servicio> servicios(String slug);

    /** Quién atiende en el negocio. */
    List<Profesional> profesionales(String slug);

    /** Horarios libres desde {@code desde} (vacío = hoy) por {@code dias} días, para estos servicios. */
    Disponibilidad disponibilidad(String slug, List<Long> servicios, String desde, int dias, Long empleadoId);

    /** Aparta la cita; registra al cliente por su teléfono si es la primera vez. */
    Cita reservar(Solicitud s);

    /** Citas activas del cliente en este negocio, de la más próxima a la más lejana. */
    List<Cita> proximas(String slug, String telefono);

    /** Cancela una cita del cliente (solo las suyas y que sigan activas); la hora queda libre. */
    Cita cancelar(String slug, String telefono, String folio);
}
