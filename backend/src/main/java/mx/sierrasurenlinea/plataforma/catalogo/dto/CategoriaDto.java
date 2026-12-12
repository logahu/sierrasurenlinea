package mx.sierrasurenlinea.plataforma.catalogo.dto;

import mx.sierrasurenlinea.plataforma.catalogo.model.Categoria;

public record CategoriaDto(Long id, String negocioSlug, String slug, String nombre, String descripcion) {

    public static CategoriaDto de(Categoria c) {
        return new CategoriaDto(c.id, c.negocio.slug, c.slug, c.nombre, c.descripcion);
    }
}
