package com.redacaoarena.duel;

import java.util.List;

public record CriterioResultadoView(
    String criterioId,
    double valor,
    double pontos,
    double maximo,
    String justificativa,
    List<String> evidencias,
    String comoMelhorar) {}
