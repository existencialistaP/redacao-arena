package com.redacaoarena.correction;

import com.redacaoarena.theme.CriterioDef;
import com.redacaoarena.theme.Modalidade;
import java.util.stream.Collectors;

public final class PromptCorrecao {

    private PromptCorrecao() {}

    public static String sistema(Modalidade modalidade) {
        String criterios = modalidade.getCriterios().stream()
            .map(def -> def.id() + " (" + def.nome() + ", escala 0.." + def.nivelMaximo() + ")")
            .collect(Collectors.joining("\n- ", "- ", ""));
        return """
            Você é um corretor de redações da banca %s.
            Critérios de avaliação:
            %s
            Linhas do texto: mínimo %d, máximo %d.
            A nota atribuída é uma estimativa; não invente notas além da escala de cada critério.
            Toda evidência deve ser um trecho literal da redação do aluno.
            Responda SOMENTE com um JSON válido, sem texto antes ou depois, no formato:
            {"criterios":[{"id":"%s","valor":0,"justificativa":"...","evidencias":["trecho literal"],"comoMelhorar":"..."}],"anulada":false,"motivosAnulacao":[],"diagnostico":"...","pontosFortes":["..."],"pontosFracos":["..."],"planoMelhoria":["..."],"confianca":0.0,"reescrita":null,"transcricao":null}
            Inclua todos os critérios listados, cada um com justificativa, ao menos uma evidência literal e como melhorar.
            """.formatted(
            modalidade.getNome(),
            criterios,
            modalidade.getLinhasMinimas(),
            modalidade.getLinhasMaximas(),
            modalidade.getCriterios().get(0).id());
    }

    public static String usuario(String tituloTema, String enunciado, String textosApoio, String textoAluno) {
        return "TEMA\n"
            + "Título: " + valorOuVazio(tituloTema) + "\n"
            + "Enunciado: " + valorOuVazio(enunciado) + "\n"
            + "Textos de apoio: " + valorOuVazio(textosApoio) + "\n\n"
            + "REDAÇÃO DO ALUNO\n"
            + "---\n"
            + valorOuVazio(textoAluno) + "\n"
            + "---";
    }

    private static String valorOuVazio(String valor) {
        return valor == null ? "" : valor;
    }
}
