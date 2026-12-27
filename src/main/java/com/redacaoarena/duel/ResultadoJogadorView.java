package com.redacaoarena.duel;

import java.util.List;
import java.util.UUID;

public record ResultadoJogadorView(
    UUID jogadorId,
    String texto,
    int linhas,
    double total,
    double totalMaximo,
    double percentual,
    boolean anulada,
    List<String> motivosAnulacao,
    String provedor,
    String modelo,
    Double confianca,
    String diagnostico,
    List<String> pontosFortes,
    List<String> pontosFracos,
    List<String> planoMelhoria,
    List<CriterioResultadoView> criterios) {}
