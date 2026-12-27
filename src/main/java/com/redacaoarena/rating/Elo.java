package com.redacaoarena.rating;

import com.redacaoarena.theme.Modalidade;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "elo")
@IdClass(EloId.class)
public class Elo {

    @Id
    @Column(name = "jogador_id", nullable = false)
    private UUID jogadorId;

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "modalidade", nullable = false, length = 20)
    private Modalidade modalidade;

    @Column(name = "rating", nullable = false, columnDefinition = "numeric(10,2)")
    private double rating;

    @Column(name = "partidas", nullable = false)
    private int partidas;

    protected Elo() {}

    public Elo(UUID jogadorId, Modalidade modalidade, double rating, int partidas) {
        this.jogadorId = jogadorId;
        this.modalidade = modalidade;
        this.rating = rating;
        this.partidas = partidas;
    }

    public UUID getJogadorId() { return jogadorId; }
    public void setJogadorId(UUID jogadorId) { this.jogadorId = jogadorId; }
    public Modalidade getModalidade() { return modalidade; }
    public void setModalidade(Modalidade modalidade) { this.modalidade = modalidade; }
    public double getRating() { return rating; }
    public void setRating(double rating) { this.rating = rating; }
    public int getPartidas() { return partidas; }
    public void setPartidas(int partidas) { this.partidas = partidas; }
}
