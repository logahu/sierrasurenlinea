package mx.sierrasurenlinea.plataforma.catalogo;

import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;

/**
 * Cuántos minutos dura un bloque de cita en un negocio (el panel lo usa para mostrar lo que dura
 * cada servicio). Lo implementa el módulo de agenda; sin él, {@link SinDuracionDeCita} da 60.
 */
public interface DuracionDeCita {

    int MINUTOS = 60;

    int minutos(Negocio n);
}
