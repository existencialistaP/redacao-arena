package com.redacaoarena.correction;

import com.redacaoarena.theme.Normalizador;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CorrecaoPersistencia {

    private static final int TAMANHO_MAX_ERRO = 4000;

    private final JobCorrecaoRepository jobs;
    private final AvaliacaoRepository avaliacoes;
    private final CriterioResultadoRepository criterios;
    private final Clock clock;

    public CorrecaoPersistencia(
        JobCorrecaoRepository jobs,
        AvaliacaoRepository avaliacoes,
        CriterioResultadoRepository criterios,
        Clock clock) {
        this.jobs = jobs;
        this.avaliacoes = avaliacoes;
        this.criterios = criterios;
        this.clock = clock;
    }

    @Transactional
    public void gravarSucesso(
        UUID jobId,
        Submissao submissao,
        ResultadoProvedor resultado,
        Normalizador.ResultadoNormalizado normalizado) {

        Instant agora = clock.instant();
        JobCorrecao job = jobs.findById(jobId).orElseThrow();
        job.setStatus(StatusJob.DONE);
        job.setAtualizadoEm(agora);
        job.setUltimoErro(null);
        jobs.save(job);

        Avaliacao avaliacao = avaliacoes
            .findBySubmissaoPartidaIdAndSubmissaoJogadorId(
                submissao.getPartidaId(), submissao.getJogadorId())
            .orElseGet(() -> {
                Avaliacao nova = new Avaliacao();
                nova.setSubmissaoPartidaId(submissao.getPartidaId());
                nova.setSubmissaoJogadorId(submissao.getJogadorId());
                nova.setStatus(StatusAvaliacao.PENDENTE);
                nova.setCriadoEm(agora);
                return nova;
            });
        CorrecaoIaDTO dto = resultado.dto();
        avaliacao.setStatus(StatusAvaliacao.CONCLUIDA);
        avaliacao.setProvedor(resultado.provedorId());
        avaliacao.setModelo(resultado.modelo());
        avaliacao.setLatenciaMs(resultado.latenciaMs());
        avaliacao.setJsonBrutoHash(sha256Hex(resultado.jsonBruto()));
        avaliacao.setTotal(normalizado.total());
        avaliacao.setTotalMaximo(normalizado.totalMaximo());
        avaliacao.setPercentual(normalizado.percentual());
        avaliacao.setAnulada(normalizado.anulada());
        avaliacao.setMotivosAnulacao(paraArray(normalizado.motivosAnulacao()));
        avaliacao.setConfianca(dto.getConfianca());
        avaliacao.setDiagnostico(dto.getDiagnostico());
        avaliacao.setPontosFortes(paraArray(dto.getPontosFortes()));
        avaliacao.setPontosFracos(paraArray(dto.getPontosFracos()));
        avaliacao.setPlanoMelhoria(paraArray(dto.getPlanoMelhoria()));
        avaliacao.setReescrita(dto.getReescrita() == null ? null : dto.getReescrita().toString());
        avaliacao.setTranscricao(dto.getTranscricao());
        avaliacao.setAtualizadoEm(agora);
        avaliacao = avaliacoes.save(avaliacao);

        List<CriterioResultado> antigos = criterios.findByAvaliacaoId(avaliacao.getId());
        if (!antigos.isEmpty()) {
            criterios.deleteAll(antigos);
            criterios.flush();
        }
        Map<String, CorrecaoIaDTO.Criterio> dtoPorId = new HashMap<>();
        if (dto.getCriterios() != null) {
            for (CorrecaoIaDTO.Criterio c : dto.getCriterios()) {
                if (c != null && c.getId() != null) {
                    dtoPorId.put(c.getId(), c);
                }
            }
        }
        List<CriterioResultado> novos = new ArrayList<>();
        for (Normalizador.CriterioNormalizado cn : normalizado.criterios()) {
            CorrecaoIaDTO.Criterio dc = dtoPorId.get(cn.id());
            CriterioResultado cr = new CriterioResultado();
            cr.setAvaliacaoId(avaliacao.getId());
            cr.setCriterioId(cn.id());
            cr.setValor(cn.valor());
            cr.setPontos(cn.pontos());
            cr.setMaximo(cn.maximo());
            cr.setJustificativa(dc == null ? null : dc.getJustificativa());
            cr.setEvidencias(dc == null ? new String[0] : paraArray(dc.getEvidencias()));
            cr.setComoMelhorar(dc == null ? null : dc.getComoMelhorar());
            novos.add(cr);
        }
        criterios.saveAll(novos);
    }

    @Transactional
    public void reagendar(UUID jobId, String erro, Duration backoff) {
        Instant agora = clock.instant();
        JobCorrecao job = jobs.findById(jobId).orElseThrow();
        job.setStatus(StatusJob.PENDING);
        job.setTentativas(job.getTentativas() + 1);
        job.setProximaTentativaEm(agora.plus(backoff));
        job.setUltimoErro(truncar(erro));
        job.setAtualizadoEm(agora);
        jobs.save(job);
    }

    @Transactional
    public void adiar(UUID jobId, Duration atraso) {
        Instant agora = clock.instant();
        JobCorrecao job = jobs.findById(jobId).orElseThrow();
        job.setStatus(StatusJob.PENDING);
        job.setProximaTentativaEm(agora.plus(atraso));
        job.setAtualizadoEm(agora);
        jobs.save(job);
    }

    @Transactional
    public void falharDefinitivo(UUID jobId, String erro) {
        Instant agora = clock.instant();
        JobCorrecao job = jobs.findById(jobId).orElseThrow();
        job.setStatus(StatusJob.FAILED);
        job.setUltimoErro(truncar(erro));
        job.setAtualizadoEm(agora);
        jobs.save(job);

        Avaliacao avaliacao = avaliacoes
            .findBySubmissaoPartidaIdAndSubmissaoJogadorId(job.getPartidaId(), job.getJogadorId())
            .orElseGet(() -> {
                Avaliacao nova = new Avaliacao();
                nova.setSubmissaoPartidaId(job.getPartidaId());
                nova.setSubmissaoJogadorId(job.getJogadorId());
                nova.setCriadoEm(agora);
                return nova;
            });
        avaliacao.setStatus(StatusAvaliacao.FALHA);
        avaliacao.setAtualizadoEm(agora);
        avaliacoes.save(avaliacao);
    }

    private static String[] paraArray(List<String> lista) {
        return lista == null ? null : lista.toArray(String[]::new);
    }

    private static String truncar(String valor) {
        if (valor == null) {
            return null;
        }
        return valor.length() > TAMANHO_MAX_ERRO ? valor.substring(0, TAMANHO_MAX_ERRO) : valor;
    }

    private static String sha256Hex(String valor) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest((valor == null ? "" : valor).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível", e);
        }
    }
}
