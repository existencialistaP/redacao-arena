package com.redacaoarena.rating;

import com.redacaoarena.theme.Modalidade;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class RatingCriterioId implements Serializable {

    private UUID jogadorId;
    private Modalidade modalidade;
    private String criterioId;

    protected RatingCriterioId() {}

    public RatingCriterioId(UUID jogadorId, Modalidade modalidade, String criterioId) {
        this.jogadorId = jogadorId;
        this.modalidade = modalidade;
        this.criterioId = criterioId;
    }

    public UUID getJogadorId() { return jogadorId; }
    public void setJogadorId(UUID jogadorId) { this.jogadorId = jogadorId; }
    public Modalidade getModalidade() { return modalidade; }
    public void setModalidade(Modalidade modalidade) { this.modalidade = modalidade; }
    public String getCriterioId() { return criterioId; }
    public void setCriterioId(String criterioId) { this.criterioId = criterioId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof RatingCriterioId other)) {
            return false;
        }
        return Objects.equals(jogadorId, other.jogadorId)
            && modalidade == other.modalidade
            && Objects.equals(criterioId, other.criterioId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(jogadorId, modalidade, criterioId);
    }
}
