package com.redacaoarena.rating;

public enum ResultadoPartida {
    VITORIA,
    DERROTA,
    EMPATE;

    /** Resultado de A em uma comparação entre A ({@code a}) e B ({@code b}). */
    public static ResultadoPartida doComparativo(double a, double b) {
        if (a > b) {
            return VITORIA;
        }
        if (a < b) {
            return DERROTA;
        }
        return EMPATE;
    }
}
