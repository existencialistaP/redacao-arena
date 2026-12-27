package com.redacaoarena.correction;

import java.util.List;
import java.util.stream.Collectors;

public class FalhaCadeiaException extends RuntimeException {

    public record Detalhe(String provedorId, FalhaProvedorException.Tipo tipo, String mensagem) {}

    private final List<Detalhe> falhas;
    private final boolean soConfiguracao;

    public FalhaCadeiaException(List<Detalhe> falhas) {
        super(mensagem(falhas));
        this.falhas = List.copyOf(falhas);
        this.soConfiguracao = !this.falhas.isEmpty()
            && this.falhas.stream()
                .allMatch(d -> d.tipo() == FalhaProvedorException.Tipo.CONFIGURACAO);
    }

    public List<Detalhe> getFalhas() { return falhas; }

    public boolean isSoConfiguracao() { return soConfiguracao; }

    private static String mensagem(List<Detalhe> falhas) {
        if (falhas.isEmpty()) {
            return "Nenhum provedor de correção habilitado";
        }
        return "Todos os provedores falharam: " + falhas.stream()
            .map(d -> d.provedorId() + " (" + d.tipo() + "): " + d.mensagem())
            .collect(Collectors.joining("; "));
    }
}
