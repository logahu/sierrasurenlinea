package mx.sierrasurenlinea.plataforma.catalogo.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import mx.sierrasurenlinea.plataforma.catalogo.model.Categoria;
import mx.sierrasurenlinea.plataforma.catalogo.model.Producto;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

/**
 * Categorías y productos de un negocio en el panel (antes dentro de AdminCatalogoResource). Los
 * nombres de los campos son el JSON que usa el frontend: no cambiarlos.
 */
public final class CatalogoAdminDtos {

    /** Fotos adicionales de un producto. */
    public static final int MAX_GALERIA = 8;

    private CatalogoAdminDtos() {
    }

    public record CategoriaAdminDto(Long id, String slug, String nombre, String descripcion, int orden,
                                    long productos) {
        public static CategoriaAdminDto de(Categoria c) {
            return new CategoriaAdminDto(c.id, c.slug, c.nombre, c.descripcion, c.orden,
                    Producto.count("categoria", c));
        }
    }

    public record CategoriaEdicion(
            @NotBlank(message = "El nombre es obligatorio.") @Size(max = 80) String nombre,
            @Size(max = 255) String descripcion,
            @Min(0) @Max(999) Integer orden) {
    }

    public record ProductoAdminDto(Long id, String nombre, String descripcion, BigDecimal precio,
                                   String unidadPrecio, List<String> caracteristicas, String imagenUrl,
                                   List<String> galeria,
                                   Long categoriaId, String categoriaNombre, boolean destacado,
                                   boolean disponible, int bloquesCita) {
        public static ProductoAdminDto de(Producto p) {
            return new ProductoAdminDto(p.id, p.nombre, p.descripcion, p.precio, p.unidadPrecio,
                    separar(p.caracteristicas), p.imagenUrl, separar(p.galeria), p.categoria.id, p.categoria.nombre,
                    p.destacado, p.disponible, p.bloquesCita);
        }
    }

    public record ProductoEdicion(
            @NotBlank(message = "El nombre es obligatorio.") @Size(max = 120) String nombre,
            @Size(max = 1000, message = "La descripción puede tener hasta 1000 caracteres.") String descripcion,
            @NotNull(message = "El precio es obligatorio.")
            @DecimalMin(value = "0", message = "El precio no puede ser negativo.")
            @DecimalMax(value = "999999.99", message = "El precio es demasiado alto.")
            @Digits(integer = 6, fraction = 2, message = "El precio lleva como máximo dos decimales.")
            BigDecimal precio,
            @Size(max = 30, message = "La unidad puede tener hasta 30 caracteres.") String unidadPrecio,
            List<@Size(max = 120, message = "Cada característica puede tener hasta 120 caracteres.") String> caracteristicas,
            @NotNull(message = "Elige la categoría.") Long categoriaId,
            boolean destacado,
            Boolean disponible,
            /** Foto subida con /fotos o una de ejemplo (img/...); vacío = no cambia. */
            String imagenUrl,
            /** Fotos adicionales en orden; null = no cambia, lista vacía = sin galería. */
            @Size(max = MAX_GALERIA, message = "La galería puede tener hasta 8 fotos.") List<String> galeria,
            /** Negocios con agenda: bloques que ocupa el servicio; null = no cambia. */
            @Min(value = 1, message = "La duración es de 1 a 24 bloques.")
            @Max(value = 24, message = "La duración es de 1 a 24 bloques.")
            Integer bloquesCita) {
    }

    public record Disponibilidad(boolean disponible) {
    }

    /** Separa una columna guardada con "|" (características, galería), sin vacíos. */
    public static List<String> separar(String texto) {
        if (texto == null || texto.isBlank()) {
            return List.of();
        }
        return Arrays.stream(texto.split("\\|")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }
}
