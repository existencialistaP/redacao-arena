package com.redacaoarena.correction;

public record ResultadoProvedor(
    String provedorId,
    String modelo,
    long latenciaMs,
    String jsonBruto,
    CorrecaoIaDTO dto) {}
