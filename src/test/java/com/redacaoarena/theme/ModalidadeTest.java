package com.redacaoarena.theme;

import static org.assertj.core.api.Assertions.assertThat;

import com.redacaoarena.theme.Normalizador.CriterioBruto;
import com.redacaoarena.theme.Normalizador.ResultadoNormalizado;
import java.util.List;
import org.junit.jupiter.api.Test;

class ModalidadeTest {

    @Test
    void enemTetosEMultiplosDe40() {
        ResultadoNormalizado r = Normalizador.normalizar(Modalidade.ENEM,
            List.of(new CriterioBruto("C1", 5), new CriterioBruto("C2", 4),
                    new CriterioBruto("C3", 3), new CriterioBruto("C4", 5),
                    new CriterioBruto("C5", 2)),
            20, false, List.of());
        assertThat(r.total()).isEqualTo(760);
        assertThat(r.totalMaximo()).isEqualTo(1000);
        assertThat(r.criterios()).extracting(c -> c.pontos())
            .containsExactly(200.0, 160.0, 120.0, 200.0, 80.0);
        assertThat(r.anulada()).isFalse();
    }

    @Test
    void enemAbaixoDe8LinhasAnula() {
        ResultadoNormalizado r = Normalizador.normalizar(Modalidade.ENEM,
            List.of(new CriterioBruto("C1", 5), new CriterioBruto("C2", 5),
                    new CriterioBruto("C3", 5), new CriterioBruto("C4", 5),
                    new CriterioBruto("C5", 5)),
            7, false, List.of());
        assertThat(r.anulada()).isTrue();
        assertThat(r.total()).isEqualTo(0);
        assertThat(r.motivosAnulacao()).contains("TEXTO_INSUFICIENTE");
    }

    @Test
    void enemValorForaDaEscalaEhLimitado() {
        ResultadoNormalizado r = Normalizador.normalizar(Modalidade.ENEM,
            List.of(new CriterioBruto("C1", 9), new CriterioBruto("C2", -1),
                    new CriterioBruto("C3", 2.6), new CriterioBruto("C4", 0),
                    new CriterioBruto("C5", 5)),
            15, false, List.of());
        assertThat(r.criterios()).extracting(c -> c.pontos())
            .containsExactly(200.0, 0.0, 120.0, 0.0, 200.0);
    }

    @Test
    void ufprTotalDependeDasLinhas() {
        assertThat(Modalidade.UFPR.totalMaximo(5)).isEqualTo(15);
        assertThat(Modalidade.UFPR.totalMaximo(6)).isEqualTo(25);

        List<CriterioBruto> notasMax = List.of("a", "b", "c", "d", "e", "f").stream()
            .map(id -> new CriterioBruto(id, 5)).toList();
        ResultadoNormalizado curta = Normalizador.normalizar(Modalidade.UFPR, notasMax, 5, false, List.of());
        assertThat(curta.total()).isEqualTo(15.0);
        assertThat(curta.criterios().get(0).maximo()).isEqualTo(2.5);

        ResultadoNormalizado longa = Normalizador.normalizar(Modalidade.UFPR, notasMax, 12, false, List.of());
        assertThat(longa.total()).isEqualTo(25.0);
    }

    @Test
    void livreTotal100() {
        ResultadoNormalizado r = Normalizador.normalizar(Modalidade.LIVRE,
            List.of(new CriterioBruto("a", 20), new CriterioBruto("b", 10),
                    new CriterioBruto("c", 0), new CriterioBruto("d", 25),
                    new CriterioBruto("e", 15)),
            10, false, List.of());
        assertThat(r.total()).isEqualTo(65.0);
        assertThat(r.totalMaximo()).isEqualTo(100);
    }

    @Test
    void anuladaPelaIaZeraTotal() {
        ResultadoNormalizado r = Normalizador.normalizar(Modalidade.ENEM,
            List.of(new CriterioBruto("C1", 5), new CriterioBruto("C2", 5),
                    new CriterioBruto("C3", 5), new CriterioBruto("C4", 5),
                    new CriterioBruto("C5", 5)),
            20, true, List.of("FUGA_TEMA"));
        assertThat(r.anulada()).isTrue();
        assertThat(r.total()).isEqualTo(0);
        assertThat(r.percentual()).isEqualTo(0);
    }

    @Test
    void contagemDeLinhasIgnoraQuebrasFinais() {
        assertThat(TextoUtil.contarLinhas("")).isEqualTo(0);
        assertThat(TextoUtil.contarLinhas("  \n\n")).isEqualTo(0);
        assertThat(TextoUtil.contarLinhas("linha1")).isEqualTo(1);
        assertThat(TextoUtil.contarLinhas("a\nb\nc\n\n")).isEqualTo(3);
        assertThat(TextoUtil.contarLinhas("a\n\nb")).isEqualTo(3);
    }
}
