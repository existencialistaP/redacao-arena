package com.redacaoarena.theme;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Normalização determinística da escala da banca (porta do avaliacao.ts):
 * limita cada critério ao teto, arredonda nível inteiro quando aplicável,
 * recalcula o total (nunca confia no total devolvido pela IA) e aplica
 * anulação por texto insuficiente.
 */
public final class Normalizador {

    private Normalizador() {}

    public record CriterioBruto(String id, double valor) {}

    public record CriterioNormalizado(String id, double valor, double pontos, double maximo) {}

    public record ResultadoNormalizado(
        double total,
        double totalMaximo,
        double percentual,
        List<CriterioNormalizado> criterios,
        boolean anulada,
        List<String> motivosAnulacao) {}

    public static ResultadoNormalizado normalizar(
        Modalidade modalidade,
        List<CriterioBruto> brutos,
        int linhas,
        boolean anuladaIa,
        List<String> motivosIa) {

        Map<String, CriterioBruto> porId = new LinkedHashMap<>();
        for (CriterioBruto b : brutos) {
            porId.put(b.id(), b);
        }

        List<String> motivos = new ArrayList<>(motivosIa == null ? List.of() : motivosIa);
        boolean insuficiente = linhas < modalidade.getLinhasMinimas();
        if (insuficiente && !motivos.contains("TEXTO_INSUFICIENTE")) {
            motivos.add("TEXTO_INSUFICIENTE");
        }
        boolean anulada = anuladaIa || insuficiente;

        double totalMaximo = modalidade.totalMaximo(linhas);
        List<CriterioNormalizado> criterios = new ArrayList<>();
        double total = 0;
        for (CriterioDef def : modalidade.getCriterios()) {
            double maximo = modalidade.criterioPontosMaximo(def, linhas);
            CriterioBruto bruto = porId.get(def.id());
            double valor = bruto == null ? 0 : clampValor(modalidade, def, bruto.valor());
            double pontos = 0;
            if (!anulada) {
                pontos = arredondar(valor / def.nivelMaximo() * maximo);
                total += pontos;
            }
            criterios.add(new CriterioNormalizado(def.id(), anulada ? 0 : valor, pontos, maximo));
        }
        total = Math.min(arredondar(total), totalMaximo);
        double percentual = anulada || totalMaximo == 0 ? 0 : arredondar(total / totalMaximo);
        return new ResultadoNormalizado(total, totalMaximo, percentual, criterios, anulada, motivos);
    }

    private static double clampValor(Modalidade modalidade, CriterioDef def, double valor) {
        double v = Math.max(0, Math.min(def.nivelMaximo(), valor));
        if (modalidade.isValorEmNivel()) {
            v = Math.round(v);
        } else {
            v = arredondar(v);
        }
        return v;
    }

    static double arredondar(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
