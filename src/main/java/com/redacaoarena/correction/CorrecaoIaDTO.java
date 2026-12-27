package com.redacaoarena.correction;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public class CorrecaoIaDTO {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Criterio {
        private String id;
        private Double valor;
        private String justificativa;
        private List<String> evidencias;
        private String comoMelhorar;

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }

        public Double getValor() { return valor; }
        public void setValor(Double valor) { this.valor = valor; }

        public String getJustificativa() { return justificativa; }
        public void setJustificativa(String justificativa) { this.justificativa = justificativa; }

        public List<String> getEvidencias() { return evidencias; }
        public void setEvidencias(List<String> evidencias) { this.evidencias = evidencias; }

        public String getComoMelhorar() { return comoMelhorar; }
        public void setComoMelhorar(String comoMelhorar) { this.comoMelhorar = comoMelhorar; }
    }

    private List<Criterio> criterios;
    private Boolean anulada;
    private List<String> motivosAnulacao;
    private String diagnostico;
    private List<String> pontosFortes;
    private List<String> pontosFracos;
    private List<String> planoMelhoria;
    private Double confianca;
    private JsonNode reescrita;
    private String transcricao;

    public List<Criterio> getCriterios() { return criterios; }
    public void setCriterios(List<Criterio> criterios) { this.criterios = criterios; }

    public Boolean getAnulada() { return anulada; }
    public void setAnulada(Boolean anulada) { this.anulada = anulada; }

    public List<String> getMotivosAnulacao() { return motivosAnulacao; }
    public void setMotivosAnulacao(List<String> motivosAnulacao) { this.motivosAnulacao = motivosAnulacao; }

    public String getDiagnostico() { return diagnostico; }
    public void setDiagnostico(String diagnostico) { this.diagnostico = diagnostico; }

    public List<String> getPontosFortes() { return pontosFortes; }
    public void setPontosFortes(List<String> pontosFortes) { this.pontosFortes = pontosFortes; }

    public List<String> getPontosFracos() { return pontosFracos; }
    public void setPontosFracos(List<String> pontosFracos) { this.pontosFracos = pontosFracos; }

    public List<String> getPlanoMelhoria() { return planoMelhoria; }
    public void setPlanoMelhoria(List<String> planoMelhoria) { this.planoMelhoria = planoMelhoria; }

    public Double getConfianca() { return confianca; }
    public void setConfianca(Double confianca) { this.confianca = confianca; }

    public JsonNode getReescrita() { return reescrita; }
    public void setReescrita(JsonNode reescrita) { this.reescrita = reescrita; }

    public String getTranscricao() { return transcricao; }
    public void setTranscricao(String transcricao) { this.transcricao = transcricao; }
}
