package com.redacaoarena.rating;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EloCalculatorTest {

    @Test
    void esperadoDeRatingsIguaisEhMeio() {
        assertThat(EloCalculator.esperado(1200, 1200)).isEqualTo(0.5);
    }

    @Test
    void vitoriaDoAzaraoValeMaisQueVitoriaDoFavorito() {
        double azarao = 1000;
        double favorito = 1200;
        double k = 24;

        double ganhoAzarao = EloCalculator.novoRating(azarao, k, 1.0,
            EloCalculator.esperado(azarao, favorito)) - azarao;
        double ganhoFavorito = EloCalculator.novoRating(favorito, k, 1.0,
            EloCalculator.esperado(favorito, azarao)) - favorito;

        assertThat(ganhoAzarao).isGreaterThan(ganhoFavorito);
    }

    @Test
    void empateComRatingsIguaisNaoAlteraRating() {
        double rating = 1200;
        double depois = EloCalculator.novoRating(rating, 24, 0.5,
            EloCalculator.esperado(1200, 1200));

        assertThat(depois).isEqualTo(rating);
    }

    @Test
    void derrotaDoFavoritoTemMagnitudeMaiorQueGanhoDoFavorito() {
        double favorito = 1200;
        double azarao = 1000;
        double k = 24;

        double ganhoFavorito = EloCalculator.novoRating(favorito, k, 1.0,
            EloCalculator.esperado(favorito, azarao)) - favorito;
        double deltaPerda = EloCalculator.novoRating(favorito, k, 0.0,
            EloCalculator.esperado(favorito, azarao)) - favorito;

        assertThat(deltaPerda).isNegative();
        assertThat(Math.abs(deltaPerda)).isGreaterThan(ganhoFavorito);
    }

    @Test
    void arredondaDuasCasasComHalfUp() {
        assertThat(EloCalculator.arredondar2(1200.005)).isEqualTo(1200.01);
        assertThat(EloCalculator.arredondar2(1200.004)).isEqualTo(1200.0);
    }
}
