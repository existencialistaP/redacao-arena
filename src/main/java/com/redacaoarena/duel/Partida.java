package com.redacaoarena.duel;

import com.redacaoarena.player.Jogador;
import com.redacaoarena.theme.Modalidade;
import com.redacaoarena.theme.Tema;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "partida")
public class Partida {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Modalidade modalidade;

    @ManyToOne
    @JoinColumn(name = "tema_id")
    private Tema tema;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ModoPartida modo;

    @Column(name = "codigo_sala", length = 6)
    private String codigoSala;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusPartida status;

    @Column(name = "deadline_escrita")
    private Instant deadlineEscrita;

    @Column(name = "criada_em", nullable = false)
    private Instant criadaEm;

    @Column(name = "iniciada_em")
    private Instant iniciadaEm;

    @Column(name = "finalizada_em")
    private Instant finalizadaEm;

    @ManyToOne
    @JoinColumn(name = "vencedor_id")
    private Jogador vencedor;

    @Column(name = "vale_elo", nullable = false)
    private boolean valeElo = true;

    @Column(nullable = false)
    private boolean suspeita;

    protected Partida() {}

    public Partida(Modalidade modalidade, ModoPartida modo, String codigoSala, Instant criadaEm) {
        this.modalidade = modalidade;
        this.modo = modo;
        this.codigoSala = codigoSala;
        this.criadaEm = criadaEm;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public Modalidade getModalidade() { return modalidade; }
    public void setModalidade(Modalidade modalidade) { this.modalidade = modalidade; }

    public Tema getTema() { return tema; }
    public void setTema(Tema tema) { this.tema = tema; }

    public ModoPartida getModo() { return modo; }
    public void setModo(ModoPartida modo) { this.modo = modo; }

    public String getCodigoSala() { return codigoSala; }
    public void setCodigoSala(String codigoSala) { this.codigoSala = codigoSala; }

    public StatusPartida getStatus() { return status; }
    public void setStatus(StatusPartida status) { this.status = status; }

    public Instant getDeadlineEscrita() { return deadlineEscrita; }
    public void setDeadlineEscrita(Instant deadlineEscrita) { this.deadlineEscrita = deadlineEscrita; }

    public Instant getCriadaEm() { return criadaEm; }
    public void setCriadaEm(Instant criadaEm) { this.criadaEm = criadaEm; }

    public Instant getIniciadaEm() { return iniciadaEm; }
    public void setIniciadaEm(Instant iniciadaEm) { this.iniciadaEm = iniciadaEm; }

    public Instant getFinalizadaEm() { return finalizadaEm; }
    public void setFinalizadaEm(Instant finalizadaEm) { this.finalizadaEm = finalizadaEm; }

    public Jogador getVencedor() { return vencedor; }
    public void setVencedor(Jogador vencedor) { this.vencedor = vencedor; }

    public boolean isValeElo() { return valeElo; }
    public void setValeElo(boolean valeElo) { this.valeElo = valeElo; }

    public boolean isSuspeita() { return suspeita; }
    public void setSuspeita(boolean suspeita) { this.suspeita = suspeita; }
}
