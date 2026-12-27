package com.redacaoarena.correction;

import com.redacaoarena.duel.DuelService;
import com.redacaoarena.duel.Partida;
import com.redacaoarena.duel.StatusPartida;
import com.redacaoarena.theme.Modalidade;
import com.redacaoarena.theme.Normalizador;
import com.redacaoarena.theme.Tema;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class CorrecaoWorker {

    private static final Logger log = LoggerFactory.getLogger(CorrecaoWorker.class);
    private static final int MAX_JOBS_POR_TICK = 5;

    private final JobCorrecaoRepository jobs;
    private final CorrecaoClaimService claimService;
    private final CorrecaoPersistencia persistencia;
    private final ProvedorClientService provedores;
    private final DuelService duels;
    private final SubmissaoRepository submissoes;
    private final CorrecaoFechamentoService fechamento;
    private final MeterRegistry meterRegistry;
    private final int maxAttempts;

    public CorrecaoWorker(
        JobCorrecaoRepository jobs,
        CorrecaoClaimService claimService,
        CorrecaoPersistencia persistencia,
        ProvedorClientService provedores,
        DuelService duels,
        SubmissaoRepository submissoes,
        CorrecaoFechamentoService fechamento,
        MeterRegistry meterRegistry,
        @Value("${redacao.correction.max-attempts:3}") int maxAttempts) {
        this.jobs = jobs;
        this.claimService = claimService;
        this.persistencia = persistencia;
        this.provedores = provedores;
        this.duels = duels;
        this.submissoes = submissoes;
        this.fechamento = fechamento;
        this.meterRegistry = meterRegistry;
        this.maxAttempts = maxAttempts;
    }

    @PostConstruct
    void registrarGaugeFila() {
        Gauge.builder("correcao.fila.pendentes", jobs,
                repo -> repo.countByStatus(StatusJob.PENDING))
            .strongReference(true)
            .register(meterRegistry);
    }

    @Scheduled(fixedDelayString = "${redacao.correction.worker-delay-ms:1500}")
    public void tick() {
        for (int i = 0; i < MAX_JOBS_POR_TICK; i++) {
            Optional<JobCorrecao> claimed = claimService.claim();
            if (claimed.isEmpty()) {
                return;
            }
            processar(claimed.get());
        }
    }

    public void processar(JobCorrecao job) {
        MDC.put("partidaId", job.getPartidaId().toString());
        try {
            processarInterno(job);
        } catch (RuntimeException e) {
            log.warn("Falha inesperada ao processar job {}", job.getId(), e);
            try {
                persistencia.falharDefinitivo(job.getId(), "Erro inesperado: " + e.getMessage());
                duels.marcarFalhaCorrecao(job.getPartidaId(), job.getJogadorId());
                duels.marcarErro(job.getPartidaId());
                meterRegistry.counter("correcao.jobs.falhos").increment();
            } catch (RuntimeException ex) {
                log.warn("Falha ao marcar job {} como falho", job.getId(), ex);
            }
        } finally {
            MDC.remove("partidaId");
        }
    }

    private void processarInterno(JobCorrecao job) {
        UUID partidaId = job.getPartidaId();
        UUID jogadorId = job.getJogadorId();
        Submissao submissao = submissoes
            .findById(new Submissao.SubmissaoId(partidaId, jogadorId))
            .orElse(null);
        if (submissao == null) {
            falharDefinitivamente(job, "Submissão não encontrada");
            return;
        }
        Partida partida = duels.obter(partidaId);
        if (partida.getStatus() == StatusPartida.WRITING) {
            persistencia.adiar(job.getId(), Duration.ofMillis(300));
            return;
        }
        if (partida.getStatus() != StatusPartida.CORRECTING) {
            persistencia.falharDefinitivo(
                job.getId(), "Partida não está em correção: " + partida.getStatus());
            duels.marcarFalhaCorrecao(partidaId, jogadorId);
            return;
        }

        Modalidade modalidade = partida.getModalidade();
        Tema tema = partida.getTema();
        ResultadoProvedor resultado;
        try {
            resultado = provedores.corrigir(
                modalidade,
                tema == null ? "" : tema.getTitulo(),
                tema == null ? "" : tema.getEnunciado(),
                tema == null ? null : tema.getTextosApoio(),
                submissao.getTexto());
        } catch (FalhaCadeiaException e) {
            log.warn("Cadeia de provedores falhou para o job {}: {}", job.getId(), e.getMessage());
            if (e.isSoConfiguracao() || job.getTentativas() + 1 >= maxAttempts) {
                falharDefinitivamente(job, e.getMessage());
            } else {
                Duration backoff = Duration.ofSeconds(10L * (job.getTentativas() + 1));
                persistencia.reagendar(job.getId(), e.getMessage(), backoff);
            }
            return;
        }

        CorrecaoIaDTO dto = resultado.dto();
        List<Normalizador.CriterioBruto> brutos = new ArrayList<>();
        if (dto.getCriterios() != null) {
            for (CorrecaoIaDTO.Criterio c : dto.getCriterios()) {
                if (c != null && c.getId() != null) {
                    brutos.add(new Normalizador.CriterioBruto(
                        c.getId(), c.getValor() == null ? 0.0 : c.getValor()));
                }
            }
        }
        Normalizador.ResultadoNormalizado normalizado = Normalizador.normalizar(
            modalidade,
            brutos,
            submissao.getLinhasContadas(),
            Boolean.TRUE.equals(dto.getAnulada()),
            dto.getMotivosAnulacao());
        persistencia.gravarSucesso(job.getId(), submissao, resultado, normalizado);
        duels.marcarCorrigido(partidaId, jogadorId);
        fechamento.fecharSeCompleto(partidaId);
    }

    private void falharDefinitivamente(JobCorrecao job, String erro) {
        persistencia.falharDefinitivo(job.getId(), erro);
        duels.marcarFalhaCorrecao(job.getPartidaId(), job.getJogadorId());
        duels.marcarErro(job.getPartidaId());
        meterRegistry.counter("correcao.jobs.falhos").increment();
    }
}
