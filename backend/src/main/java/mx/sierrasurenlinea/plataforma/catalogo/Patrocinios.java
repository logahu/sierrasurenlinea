package mx.sierrasurenlinea.plataforma.catalogo;

import java.util.Map;

/**
 * Negocios patrocinados hoy en el directorio y su lugar (0 = primero). Lo implementa el módulo
 * de publicidad; sin él, {@link SinPatrocinios} no patrocina a nadie.
 */
public interface Patrocinios {

    /** id del negocio → posición, solo de los patrocinados hoy. */
    Map<Long, Integer> deHoy();
}
