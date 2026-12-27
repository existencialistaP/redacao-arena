package com.redacaoarena.correction;

public class FalhaProvedorException extends RuntimeException {

    public enum Tipo {
        TRANSIENTE,
        CONFIGURACAO,
        RESPOSTA_INVALIDA
    }

    private final String provedorId;
    private final Tipo tipo;

    public FalhaProvedorException(String provedorId, Tipo tipo, String mensagem) {
        super(mensagem);
        this.provedorId = provedorId;
        this.tipo = tipo;
    }

    public FalhaProvedorException(String provedorId, Tipo tipo, String mensagem, Throwable causa) {
        super(mensagem, causa);
        this.provedorId = provedorId;
        this.tipo = tipo;
    }

    public String getProvedorId() { return provedorId; }
    public Tipo getTipo() { return tipo; }
}
