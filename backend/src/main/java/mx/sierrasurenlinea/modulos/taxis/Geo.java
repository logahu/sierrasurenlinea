package mx.sierrasurenlinea.modulos.taxis;

import java.math.BigDecimal;

/**
 * Distancia y tiempo aproximado en el pueblo, sin servicio de rutas: línea recta × 1.35 (las calles
 * no van derecho) a 22 km/h de promedio.
 */
public final class Geo {

    static final double FACTOR_CALLES = 1.35;
    static final double KMH = 22.0;

    /**
     * Tamaño de la cuadrícula del mapa del pasajero, en grados (unos 250 m en Miahuatlán). El pasajero
     * ve el centro del cuadro donde está el taxi, no su posición exacta.
     */
    public static final double CELDA_APROX = 0.0025;
    /** Lo que se le dice al pasajero: «ubicación aproximada, ± N m». */
    public static final int METROS_APROX = 250;

    private Geo() {
    }

    /** Kilómetros en línea recta (fórmula del haversine). */
    public static double km(double lat1, double lng1, double lat2, double lng2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.asin(Math.sqrt(a));
    }

    public static double km(BigDecimal lat1, BigDecimal lng1, BigDecimal lat2, BigDecimal lng2) {
        return km(lat1.doubleValue(), lng1.doubleValue(), lat2.doubleValue(), lng2.doubleValue());
    }

    /** Minutos aproximados para recorrer esa distancia en línea recta (al menos 1). */
    public static int minutos(double kmLineaRecta) {
        return Math.max(1, (int) Math.ceil(kmLineaRecta * FACTOR_CALLES / KMH * 60));
    }

    /** Kilómetros con un decimal, para mostrar. */
    public static double redondo(double km) {
        return Math.round(km * 10) / 10.0;
    }

    /** El centro del cuadro de {@link #CELDA_APROX} donde cae la coordenada, con 6 decimales. */
    public static double aproximada(double grados) {
        double centro = (Math.floor(grados / CELDA_APROX) + 0.5) * CELDA_APROX;
        return Math.round(centro * 1_000_000) / 1_000_000.0;
    }
}
