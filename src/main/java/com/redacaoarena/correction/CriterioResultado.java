package com.redacaoarena.correction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "criterio_resultado")
@IdClass(CriterioResultado.CriterioResultadoId.class)
public class CriterioResultado {

    public static class CriterioResultadoId implements Serializable {
        private UUID avaliacaoId;
        private String criterioId;

        public CriterioResultadoId() {}

        public CriterioResultadoId(UUID avaliacaoId, String criterioId) {
            this.avaliacaoId = avaliacaoId;
            this.criterioId = criterioId;
        }

        public UUID getAvaliacaoId() { return avaliacaoId; }
        public void setAvaliacaoId(UUID avaliacaoId) { this.avaliacaoId = avaliacaoId; }

        public String getCriterioId() { return criterioId; }
        public void setCriterioId(String criterioId) { this.criterioId = criterioId; }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof CriterioResultadoId other)) return false;
            return Objects.equals(avaliacaoId, other.avaliacaoId)
                && Objects.equals(criterioId, other.criterioId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(avaliacaoId, criterioId);
        }
    }

    @Id
    @Column(name = "avaliacao_id")
    private UUID avaliacaoId;

    @Id
    @Column(name = "criterio_id", length = 10)
    private String criterioId;

    @Column(nullable = false, columnDefinition = "numeric(8,2)")
    private double valor;

    @Column(nullable = false, columnDefinition = "numeric(8,2)")
    private double pontos;

    @Column(nullable = false, columnDefinition = "numeric(8,2)")
    private double maximo;

    @Column(columnDefinition = "text")
    private String justificativa;

    @Column(columnDefinition = "text[]")
    private String[] evidencias;

    @Column(name = "como_melhorar", columnDefinition = "text")
    private String comoMelhorar;

    protected CriterioResultado() {}

    public CriterioResultado(UUID avaliacaoId, String criterioId, double valor, double pontos,
                             double maximo, String justificativa, String[] evidencias,
                             String comoMelhorar) {
        this.avaliacaoId = avaliacaoId;
        this.criterioId = criterioId;
        this.valor = valor;
        this.pontos = pontos;
        this.maximo = maximo;
        this.justificativa = justificativa;
        this.evidencias = evidencias;
        this.comoMelhorar = comoMelhorar;
    }

    public UUID getAvaliacaoId() { return avaliacaoId; }
    public void setAvaliacaoId(UUID avaliacaoId) { this.avaliacaoId = avaliacaoId; }

    public String getCriterioId() { return criterioId; }
    public void setCriterioId(String criterioId) { this.criterioId = criterioId; }

    public double getValor() { return valor; }
    public void setValor(double valor) { this.valor = valor; }

    public double getPontos() { return pontos; }
    public void setPontos(double pontos) { this.pontos = pontos; }

    public double getMaximo() { return maximo; }
    public void setMaximo(double maximo) { this.maximo = maximo; }

    public String getJustificativa() { return justificativa; }
    public void setJustificativa(String justificativa) { this.justificativa = justificativa; }

    public String[] getEvidencias() { return evidencias; }
    public void setEvidencias(String[] evidencias) { this.evidencias = evidencias; }

    public String getComoMelhorar() { return comoMelhorar; }
    public void setComoMelhorar(String comoMelhorar) { this.comoMelhorar = comoMelhorar; }
}
