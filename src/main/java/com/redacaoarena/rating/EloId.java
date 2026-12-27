package com.redacaoarena.rating;

import com.redacaoarena.theme.Modalidade;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class EloId implements Serializable {

    private UUID jogadorId;
    private Modalidade modalidade;

    protected EloId() {}

    public EloId(UUID jogadorId, Modalidade modalidade) {
        this.jogadorId = jogadorId;
        this.modalidade = modalidade;
    }

    public UUID getJogadorId() { return jogadorId; }
    public void setJogadorId(UUID jogadorId) { this.jogadorId = jogadorId; }
    public Modalidade getModalidade() { return modalidade; }
    public void setModalidade(Modalidade modalidade) { this.modalidade = modalidade; }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof EloId other)) {
            return false;
        }
        return Objects.equals(jogadorId, other.jogadorId) && modalidade == other.modalidade;
    }

    @Override
    public int hashCode() {
        return Objects.hash(jogadorId, modalidade);
    }
}
