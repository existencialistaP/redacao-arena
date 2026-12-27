package com.redacaoarena.correction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "submissao")
@IdClass(Submissao.SubmissaoId.class)
public class Submissao {

    public static class SubmissaoId implements Serializable {
        private UUID partidaId;
        private UUID jogadorId;

        public SubmissaoId() {}

        public SubmissaoId(UUID partidaId, UUID jogadorId) {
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
            if (!(o instanceof SubmissaoId other)) return false;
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

    @Column(nullable = false, columnDefinition = "text")
    private String texto;

    @Column(name = "linhas_contadas", nullable = false)
    private int linhasContadas;

    @Column(nullable = false)
    private int caracteres;

    @Column(name = "enviada_em", nullable = false)
    private Instant enviadaEm;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    protected Submissao() {}

    public Submissao(UUID partidaId, UUID jogadorId, String texto, int linhasContadas,
                     int caracteres, Instant enviadaEm, String idempotencyKey) {
        this.partidaId = partidaId;
        this.jogadorId = jogadorId;
        this.texto = texto;
        this.linhasContadas = linhasContadas;
        this.caracteres = caracteres;
        this.enviadaEm = enviadaEm;
        this.idempotencyKey = idempotencyKey;
    }

    public UUID getPartidaId() { return partidaId; }
    public void setPartidaId(UUID partidaId) { this.partidaId = partidaId; }

    public UUID getJogadorId() { return jogadorId; }
    public void setJogadorId(UUID jogadorId) { this.jogadorId = jogadorId; }

    public String getTexto() { return texto; }
    public void setTexto(String texto) { this.texto = texto; }

    public int getLinhasContadas() { return linhasContadas; }
    public void setLinhasContadas(int linhasContadas) { this.linhasContadas = linhasContadas; }

    public int getCaracteres() { return caracteres; }
    public void setCaracteres(int caracteres) { this.caracteres = caracteres; }

    public Instant getEnviadaEm() { return enviadaEm; }
    public void setEnviadaEm(Instant enviadaEm) { this.enviadaEm = enviadaEm; }

    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
}
