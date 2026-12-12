package mx.sierrasurenlinea.plataforma.avisos;

import jakarta.validation.constraints.NotBlank;

/** Lo que manda el navegador al activar los avisos push (Web Push). */
public record Suscripcion(@NotBlank String endpoint, @NotBlank String p256dh, @NotBlank String auth) {
}
