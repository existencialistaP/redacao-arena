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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "avaliacao")
public class Avaliacao {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "submissao_partida_id", nullable = false)
    private UUID submissaoPartidaId;

    @Column(name = "submissao_jogador_id", nullable = false)
    private UUID submissaoJogadorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusAvaliacao status;

    @Column(length = 40)
    private String provedor;

    @Column(length = 120)
    private String modelo;

    @Column(name = "latencia_ms")
    private Long latenciaMs;

    @Column(name = "json_bruto_hash", length = 64)
    private String jsonBrutoHash;

    @Column(columnDefinition = "numeric(8,2)")
    private double total;

    @Column(name = "total_maximo", columnDefinition = "numeric(8,2)")
    private double totalMaximo;

    @Column(columnDefinition = "numeric(6,4)")
    private double percentual;

    private Boolean anulada;

    @Column(name = "motivos_anulacao", columnDefinition = "text[]")
    private String[] motivosAnulacao;

    @Column(columnDefinition = "numeric(6,4)")
    private Double confianca;

    @Column(columnDefinition = "text")
    private String diagnostico;

    @Column(name = "pontos_fortes", columnDefinition = "text[]")
    private String[] pontosFortes;

    @Column(name = "pontos_fracos", columnDefinition = "text[]")
    private String[] pontosFracos;

    @Column(name = "plano_melhoria", columnDefinition = "text[]")
    private String[] planoMelhoria;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String reescrita;

    @Column(columnDefinition = "text")
    private String transcricao;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getSubmissaoPartidaId() { return submissaoPartidaId; }
    public void setSubmissaoPartidaId(UUID submissaoPartidaId) { this.submissaoPartidaId = submissaoPartidaId; }

    public UUID getSubmissaoJogadorId() { return submissaoJogadorId; }
    public void setSubmissaoJogadorId(UUID submissaoJogadorId) { this.submissaoJogadorId = submissaoJogadorId; }

    public StatusAvaliacao getStatus() { return status; }
    public void setStatus(StatusAvaliacao status) { this.status = status; }

    public String getProvedor() { return provedor; }
    public void setProvedor(String provedor) { this.provedor = provedor; }

    public String getModelo() { return modelo; }
    public void setModelo(String modelo) { this.modelo = modelo; }

    public Long getLatenciaMs() { return latenciaMs; }
    public void setLatenciaMs(Long latenciaMs) { this.latenciaMs = latenciaMs; }

    public String getJsonBrutoHash() { return jsonBrutoHash; }
    public void setJsonBrutoHash(String jsonBrutoHash) { this.jsonBrutoHash = jsonBrutoHash; }

    public double getTotal() { return total; }
    public void setTotal(double total) { this.total = total; }

    public double getTotalMaximo() { return totalMaximo; }
    public void setTotalMaximo(double totalMaximo) { this.totalMaximo = totalMaximo; }

    public double getPercentual() { return percentual; }
    public void setPercentual(double percentual) { this.percentual = percentual; }

    public Boolean getAnulada() { return anulada; }
    public void setAnulada(Boolean anulada) { this.anulada = anulada; }

    public String[] getMotivosAnulacao() { return motivosAnulacao; }
    public void setMotivosAnulacao(String[] motivosAnulacao) { this.motivosAnulacao = motivosAnulacao; }

    public Double getConfianca() { return confianca; }
    public void setConfianca(Double confianca) { this.confianca = confianca; }

    public String getDiagnostico() { return diagnostico; }
    public void setDiagnostico(String diagnostico) { this.diagnostico = diagnostico; }

    public String[] getPontosFortes() { return pontosFortes; }
    public void setPontosFortes(String[] pontosFortes) { this.pontosFortes = pontosFortes; }

    public String[] getPontosFracos() { return pontosFracos; }
    public void setPontosFracos(String[] pontosFracos) { this.pontosFracos = pontosFracos; }

    public String[] getPlanoMelhoria() { return planoMelhoria; }
    public void setPlanoMelhoria(String[] planoMelhoria) { this.planoMelhoria = planoMelhoria; }

    public String getReescrita() { return reescrita; }
    public void setReescrita(String reescrita) { this.reescrita = reescrita; }

    public String getTranscricao() { return transcricao; }
    public void setTranscricao(String transcricao) { this.transcricao = transcricao; }

    public Instant getCriadoEm() { return criadoEm; }
    public void setCriadoEm(Instant criadoEm) { this.criadoEm = criadoEm; }

    public Instant getAtualizadoEm() { return atualizadoEm; }
    public void setAtualizadoEm(Instant atualizadoEm) { this.atualizadoEm = atualizadoEm; }
}
