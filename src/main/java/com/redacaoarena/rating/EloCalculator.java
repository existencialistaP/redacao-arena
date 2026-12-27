package com.redacaoarena.rating;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class EloCalculator {

    private EloCalculator() {}

    public static double esperado(double ra, double rb) {
        return 1.0 / (1.0 + Math.pow(10.0, (rb - ra) / 400.0));
    }

    public static double novoRating(double atual, double k, double score, double esperado) {
        return arredondar2(atual + k * (score - esperado));
    }

    public static double arredondar2(double valor) {
        return BigDecimal.valueOf(valor).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
