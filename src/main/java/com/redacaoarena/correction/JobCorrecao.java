package com.redacaoarena.correction;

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
@Table(name = "job_correcao")
public class JobCorrecao {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "partida_id", nullable = false)
    private UUID partidaId;

    @Column(name = "jogador_id", nullable = false)
    private UUID jogadorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusJob status;

    @Column(nullable = false)
    private int tentativas;

    @Column(name = "proxima_tentativa_em", nullable = false)
    private Instant proximaTentativaEm;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    @Column(name = "ultimo_erro", columnDefinition = "text")
    private String ultimoErro;

    protected JobCorrecao() {}

    public JobCorrecao(UUID partidaId, UUID jogadorId, StatusJob status, int tentativas,
                       Instant proximaTentativaEm, Instant criadoEm, Instant atualizadoEm) {
        this.partidaId = partidaId;
        this.jogadorId = jogadorId;
        this.status = status;
        this.tentativas = tentativas;
        this.proximaTentativaEm = proximaTentativaEm;
        this.criadoEm = criadoEm;
        this.atualizadoEm = atualizadoEm;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getPartidaId() { return partidaId; }
    public void setPartidaId(UUID partidaId) { this.partidaId = partidaId; }

    public UUID getJogadorId() { return jogadorId; }
    public void setJogadorId(UUID jogadorId) { this.jogadorId = jogadorId; }

    public StatusJob getStatus() { return status; }
    public void setStatus(StatusJob status) { this.status = status; }

    public int getTentativas() { return tentativas; }
    public void setTentativas(int tentativas) { this.tentativas = tentativas; }

    public Instant getProximaTentativaEm() { return proximaTentativaEm; }
    public void setProximaTentativaEm(Instant proximaTentativaEm) { this.proximaTentativaEm = proximaTentativaEm; }

    public Instant getCriadoEm() { return criadoEm; }
    public void setCriadoEm(Instant criadoEm) { this.criadoEm = criadoEm; }

    public Instant getAtualizadoEm() { return atualizadoEm; }
    public void setAtualizadoEm(Instant atualizadoEm) { this.atualizadoEm = atualizadoEm; }

    public String getUltimoErro() { return ultimoErro; }
    public void setUltimoErro(String ultimoErro) { this.ultimoErro = ultimoErro; }
}
