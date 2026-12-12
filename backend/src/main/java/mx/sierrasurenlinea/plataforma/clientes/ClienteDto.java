package mx.sierrasurenlinea.plataforma.clientes;

import java.math.BigDecimal;
import java.time.Instant;

/** Datos de la cuenta del cliente (nunca la contraseña). */
public record ClienteDto(Long id, String nombre, String telefono, String correo, String direccion, BigDecimal lat,
                         BigDecimal lng, boolean activo, Instant creado, Instant ultimoAcceso, boolean probador,
                         /** «avatar:flor», URL de su foto o null (iniciales). */
                         String avatar,
                         /** Dio permiso para recibir promociones y novedades. */
                         boolean aceptaPromociones) {

    public static ClienteDto de(Cliente c) {
        return new ClienteDto(c.id, c.nombre, c.telefono, c.correo, c.direccion, c.lat, c.lng, c.activo, c.creado,
                c.ultimoAcceso, c.probador, c.avatar, c.aceptaPromociones);
    }
}
