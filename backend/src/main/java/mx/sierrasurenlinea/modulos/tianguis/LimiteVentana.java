package mx.sierrasurenlinea.modulos.tianguis;

import java.time.Duration;

/** El freno en memoria de la plataforma, con el nombre que ya usa el tianguis. */
public class LimiteVentana extends mx.sierrasurenlinea.plataforma.comun.LimiteVentana {

    public LimiteVentana(int maximo, Duration ventana) {
        super(maximo, ventana);
    }
}
