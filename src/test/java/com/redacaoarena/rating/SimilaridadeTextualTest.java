package com.redacaoarena.rating;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SimilaridadeTextualTest {

    private static final String TEXTO_BASE =
        "A leitura crítica da obra exige atenção ao narrador personagem e ao contexto histórico";

    @Test
    void textosIdenticosTemSimilaridadeUmESaoSuspeitos() {
        double similaridade = SimilaridadeTextual.jaccard5Grams(TEXTO_BASE, TEXTO_BASE);

        assertThat(similaridade).isEqualTo(1.0);
        assertThat(SimilaridadeTextual.ehSuspeita(TEXTO_BASE, TEXTO_BASE, 0.8)).isTrue();
    }

    @Test
    void textosTotalmenteDistintosTemSimilaridadeBaixa() {
        String outro = "Matematica financeira estuda juros compostos inflacao indices contratos";
        double similaridade = SimilaridadeTextual.jaccard5Grams(TEXTO_BASE, outro);

        assertThat(similaridade).isLessThan(0.2);
        assertThat(SimilaridadeTextual.ehSuspeita(TEXTO_BASE, outro, 0.8)).isFalse();
    }

    @Test
    void textoParecidoMasReescritoFicaEntreZeroEUm() {
        String reescrito =
            "A leitura crítica da obra exige atenção ao narrador personagem e ao contexto social";
        double identicos = SimilaridadeTextual.jaccard5Grams(TEXTO_BASE, TEXTO_BASE);
        double similaridade = SimilaridadeTextual.jaccard5Grams(TEXTO_BASE, reescrito);

        assertThat(similaridade).isGreaterThan(0.0).isLessThan(1.0);
        assertThat(similaridade).isLessThan(identicos);
    }

    @Test
    void umTextoVazioNaoEhSimilar() {
        assertThat(SimilaridadeTextual.jaccard5Grams(TEXTO_BASE, "")).isEqualTo(0.0);
        assertThat(SimilaridadeTextual.jaccard5Grams("", TEXTO_BASE)).isEqualTo(0.0);
    }
}
