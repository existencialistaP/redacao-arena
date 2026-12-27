package com.redacaoarena.theme;

import java.util.List;

/**
 * Regras versionadas das bancas (spec §3), portadas do avaliador-redacao.
 * Constantes aqui são a fonte de verdade — o prompt da IA referencia estas
 * definições, nunca o inverso.
 */
public enum Modalidade {

    ENEM("ENEM", "ENEM", 8, 30,
        List.of(
            new CriterioDef("C1", "Escrita formal da língua portuguesa", 5, 200),
            new CriterioDef("C2", "Tema e repertório sociocultural", 5, 200),
            new CriterioDef("C3", "Argumentação", 5, 200),
            new CriterioDef("C4", "Coesão", 5, 200),
            new CriterioDef("C5", "Proposta de intervenção", 5, 200)),
        true),
    UFPR("UFPR", "UFPR", 1, 15,
        List.of(
            new CriterioDef("a", "Critério a", 5, 0),
            new CriterioDef("b", "Critério b", 5, 0),
            new CriterioDef("c", "Critério c", 5, 0),
            new CriterioDef("d", "Critério d", 5, 0),
            new CriterioDef("e", "Critério e", 5, 0),
            new CriterioDef("f", "Critério f", 5, 0)),
        true),
    LIVRE("LIVRE", "Livre", 1, 30,
        List.of(
            new CriterioDef("a", "Critério a", 20, 20),
            new CriterioDef("b", "Critério b", 20, 20),
            new CriterioDef("c", "Critério c", 20, 20),
            new CriterioDef("d", "Critério d", 20, 20),
            new CriterioDef("e", "Critério e", 20, 20)),
        false);

    private final String id;
    private final String nome;
    private final int linhasMinimas;
    private final int linhasMaximas;
    private final List<CriterioDef> criterios;
    /** true quando o valor do critério é um nível inteiro (0..nivelMaximo). */
    private final boolean valorEmNivel;

    Modalidade(String id, String nome, int linhasMinimas, int linhasMaximas,
               List<CriterioDef> criterios, boolean valorEmNivel) {
        this.id = id;
        this.nome = nome;
        this.linhasMinimas = linhasMinimas;
        this.linhasMaximas = linhasMaximas;
        this.criterios = criterios;
        this.valorEmNivel = valorEmNivel;
    }

    /** Total máximo da modalidade para um texto com {@code linhas} linhas. */
    public double totalMaximo(int linhas) {
        return switch (this) {
            case ENEM -> 1000;
            case UFPR -> linhas <= 5 ? 15 : 25;
            case LIVRE -> 100;
        };
    }

    /** Teto de pontos de um critério para um texto com {@code linhas} linhas. */
    public double criterioPontosMaximo(CriterioDef criterio, int linhas) {
        if (this == UFPR) {
            return totalMaximo(linhas) / criterios.size();
        }
        return criterio.pontosMaximo();
    }

    /** Duração-padrão de escrita escrita em minutos (ENEM 30; demais 30 no MVP). */
    public int duracaoMinutosPadrao() {
        return 30;
    }

    public String getId() { return id; }
    public String getNome() { return nome; }
    public int getLinhasMinimas() { return linhasMinimas; }
    public int getLinhasMaximas() { return linhasMaximas; }
    public List<CriterioDef> getCriterios() { return criterios; }
    public boolean isValorEmNivel() { return valorEmNivel; }

    public CriterioDef criterio(String idCriterio) {
        return criterios.stream()
            .filter(c -> c.id().equals(idCriterio))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Critério desconhecido: " + idCriterio));
    }
}
