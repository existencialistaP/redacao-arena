package com.redacaoarena.duel;

import com.redacaoarena.player.Jogador;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "participante")
@IdClass(Participante.ParticipanteId.class)
public class Participante {

    public static class ParticipanteId implements Serializable {
        private UUID partidaId;
        private UUID jogadorId;

        public ParticipanteId() {}

        public ParticipanteId(UUID partidaId, UUID jogadorId) {
            this.partidaId = partidaId;
            this.jogadorId = jogadorId;
        }

        public UUID getPartidaId() { return partidaId; }
        public void setPartidaId(UUID partidaId) { this.partidaId = partidaId; }

        public UUID getJogadorId() { return jogadorId; }
        public void setJogadorId(UUID jogadorId) { this.jogadorId = jogadorId; }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof ParticipanteId other)) return false;
            return Objects.equals(partidaId, other.partidaId)
                && Objects.equals(jogadorId, other.jogadorId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(partidaId, jogadorId);
        }
    }

    @Id
    @Column(name = "partida_id")
    private UUID partidaId;

    @Id
    @Column(name = "jogador_id")
    private UUID jogadorId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "partida_id", insertable = false, updatable = false)
    private Partida partida;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "jogador_id", insertable = false, updatable = false)
    private Jogador jogador;

    @Column(nullable = false)
    private int slot;

    @Column(name = "rascunho_texto", columnDefinition = "text")
    private String rascunhoTexto;

    @Column(name = "rascunho_atualizado_em")
    private Instant rascunhoAtualizadoEm;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusParticipante status;

    protected Participante() {}

    public Participante(Partida partida, Jogador jogador, int slot, StatusParticipante status) {
        this.partida = partida;
        this.partidaId = partida.getId();
        this.jogador = jogador;
        this.jogadorId = jogador.getId();
        this.slot = slot;
        this.status = status;
    }

    public UUID getPartidaId() { return partidaId; }
    public void setPartidaId(UUID partidaId) { this.partidaId = partidaId; }

    public UUID getJogadorId() { return jogadorId; }
    public void setJogadorId(UUID jogadorId) { this.jogadorId = jogadorId; }

    public Partida getPartida() { return partida; }
    public void setPartida(Partida partida) { this.partida = partida; }

    public Jogador getJogador() { return jogador; }
    public void setJogador(Jogador jogador) { this.jogador = jogador; }

    public int getSlot() { return slot; }
    public void setSlot(int slot) { this.slot = slot; }

    public String getRascunhoTexto() { return rascunhoTexto; }
    public void setRascunhoTexto(String rascunhoTexto) { this.rascunhoTexto = rascunhoTexto; }

    public Instant getRascunhoAtualizadoEm() { return rascunhoAtualizadoEm; }
    public void setRascunhoAtualizadoEm(Instant rascunhoAtualizadoEm) { this.rascunhoAtualizadoEm = rascunhoAtualizadoEm; }

    public StatusParticipante getStatus() { return status; }
    public void setStatus(StatusParticipante status) { this.status = status; }
}
