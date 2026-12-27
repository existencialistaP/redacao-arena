package com.redacaoarena.rating;

import com.redacaoarena.theme.Modalidade;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "elo_historico")
public class EloHistorico {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "jogador_id", nullable = false)
    private UUID jogadorId;

    @Column(name = "partida_id", nullable = false)
    private UUID partidaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "modalidade", nullable = false, length = 20)
    private Modalidade modalidade;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 20)
    private TipoRating tipo;

    @Column(name = "criterio_id", length = 10)
    private String criterioId;

    @Column(name = "rating_antes", nullable = false, columnDefinition = "numeric(10,2)")
    private double ratingAntes;

    @Column(name = "rating_depois", nullable = false, columnDefinition = "numeric(10,2)")
    private double ratingDepois;

    @Column(name = "delta", nullable = false, columnDefinition = "numeric(10,2)")
    private double delta;

    @Enumerated(EnumType.STRING)
    @Column(name = "resultado", nullable = false, length = 20)
    private ResultadoPartida resultado;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    protected EloHistorico() {}

    public EloHistorico(UUID jogadorId, UUID partidaId, Modalidade modalidade, TipoRating tipo,
                        String criterioId, double ratingAntes, double ratingDepois, double delta,
                        ResultadoPartida resultado) {
        this.jogadorId = jogadorId;
        this.partidaId = partidaId;
        this.modalidade = modalidade;
        this.tipo = tipo;
        this.criterioId = criterioId;
        this.ratingAntes = ratingAntes;
        this.ratingDepois = ratingDepois;
        this.delta = delta;
        this.resultado = resultado;
        this.criadoEm = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getJogadorId() { return jogadorId; }
    public void setJogadorId(UUID jogadorId) { this.jogadorId = jogadorId; }
    public UUID getPartidaId() { return partidaId; }
    public void setPartidaId(UUID partidaId) { this.partidaId = partidaId; }
    public Modalidade getModalidade() { return modalidade; }
    public void setModalidade(Modalidade modalidade) { this.modalidade = modalidade; }
    public TipoRating getTipo() { return tipo; }
    public void setTipo(TipoRating tipo) { this.tipo = tipo; }
    public String getCriterioId() { return criterioId; }
    public void setCriterioId(String criterioId) { this.criterioId = criterioId; }
    public double getRatingAntes() { return ratingAntes; }
    public void setRatingAntes(double ratingAntes) { this.ratingAntes = ratingAntes; }
    public double getRatingDepois() { return ratingDepois; }
    public void setRatingDepois(double ratingDepois) { this.ratingDepois = ratingDepois; }
    public double getDelta() { return delta; }
    public void setDelta(double delta) { this.delta = delta; }
    public ResultadoPartida getResultado() { return resultado; }
    public void setResultado(ResultadoPartida resultado) { this.resultado = resultado; }
    public Instant getCriadoEm() { return criadoEm; }
    public void setCriadoEm(Instant criadoEm) { this.criadoEm = criadoEm; }
}
