package com.redacaoarena.correction;

import com.redacaoarena.common.ApiException;
import com.redacaoarena.duel.DuelEventService;
import com.redacaoarena.duel.DuelService;
import com.redacaoarena.duel.Partida;
import com.redacaoarena.duel.PartidaRepository;
import com.redacaoarena.duel.Participante;
import com.redacaoarena.duel.StatusPartida;
import com.redacaoarena.player.Jogador;
import com.redacaoarena.theme.TextoUtil;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SubmissaoService {

    public record Aceite(UUID partidaId, UUID jogadorId, String status, Instant enviadaEm) {}

    private static final String STATUS_ACEITO = "ACEITO";

    private final DuelService duels;
    private final DuelEventService eventos;
    private final SubmissaoRepository submissoes;
    private final JobCorrecaoRepository jobs;
    private final PartidaRepository partidas;
    private final Clock clock;
    private final Duration gracaSubmissao;

    public SubmissaoService(
        DuelService duels,
        DuelEventService eventos,
        SubmissaoRepository submissoes,
        JobCorrecaoRepository jobs,
        PartidaRepository partidas,
        Clock clock,
        @Value("${redacao.duel.submit-grace:2s}") Duration gracaSubmissao) {
        this.duels = duels;
        this.eventos = eventos;
        this.submissoes = submissoes;
        this.jobs = jobs;
        this.partidas = partidas;
        this.clock = clock;
        this.gracaSubmissao = gracaSubmissao;
    }

    @Transactional
    public Aceite enviar(UUID partidaId, Jogador jogador, String idempotencyKey, String texto) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IDEMPOTENCY_KEY_AUSENTE",
                "Header Idempotency-Key é obrigatório");
        }
        Partida partida = duels.obter(partidaId);
        duels.participanteDe(partidaId, jogador.getId());

        Submissao.SubmissaoId id = new Submissao.SubmissaoId(partidaId, jogador.getId());
        Submissao existente = submissoes.findById(id).orElse(null);
        if (existente != null) {
            if (idempotencyKey.equals(existente.getIdempotencyKey())) {
                return new Aceite(partidaId, jogador.getId(), STATUS_ACEITO, existente.getEnviadaEm());
            }
            throw ApiException.conflito("JA_SUBMETIDO", "Texto já foi submetido");
        }

        if (partida.getStatus() != StatusPartida.WRITING) {
            throw ApiException.conflito("ESTADO_INVALIDO", "Partida não está em escrita");
        }
        Instant agora = clock.instant();
        if (partida.getDeadlineEscrita() != null
            && agora.isAfter(partida.getDeadlineEscrita().plus(gracaSubmissao))) {
            throw ApiException.conflito("PRAZO_ENCERRADO", "O prazo de escrita encerrou");
        }
        if (texto == null || texto.isBlank()) {
            throw ApiException.naoProcessavel("TEXTO_VAZIO", "O texto da redação está vazio");
        }
        int linhas = TextoUtil.contarLinhas(texto);
        if (linhas > partida.getModalidade().getLinhasMaximas()) {
            throw ApiException.naoProcessavel("TEXTO_ACIMA_DO_LIMITE",
                "O texto ultrapassa o limite de linhas da modalidade");
        }

        Submissao outra = submissoes.findByIdempotencyKey(idempotencyKey).orElse(null);
        if (outra != null) {
            throw ApiException.conflito("IDEMPOTENCY_KEY_EM_USO", "Idempotency-Key já utilizada");
        }

        Submissao submissao = new Submissao(
            partidaId, jogador.getId(), texto, linhas, TextoUtil.contarCaracteres(texto),
            agora, idempotencyKey);
        JobCorrecao job = new JobCorrecao(
            partidaId, jogador.getId(), StatusJob.PENDING, 0, agora, agora, agora);
        try {
            submissoes.saveAndFlush(submissao);
            jobs.save(job);
        } catch (DataIntegrityViolationException e) {
            Submissao porChave = submissoes.findByIdempotencyKey(idempotencyKey).orElse(null);
            if (porChave != null
                && partidaId.equals(porChave.getPartidaId())
                && jogador.getId().equals(porChave.getJogadorId())) {
                return new Aceite(partidaId, jogador.getId(), STATUS_ACEITO, porChave.getEnviadaEm());
            }
            Submissao porParticipante = submissoes.findById(id).orElse(null);
            if (porParticipante != null) {
                if (idempotencyKey.equals(porParticipante.getIdempotencyKey())) {
                    return new Aceite(partidaId, jogador.getId(), STATUS_ACEITO,
                        porParticipante.getEnviadaEm());
                }
                throw ApiException.conflito("JA_SUBMETIDO", "Texto já foi submetido");
            }
            throw ApiException.conflito("IDEMPOTENCY_KEY_EM_USO", "Idempotency-Key já utilizada");
        }

        duels.registrarSubmissao(partidaId, jogador.getId());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("jogadorId", jogador.getId());
        eventos.publicar(partidaId, "OpponentSubmitted", payload);
        return new Aceite(partidaId, jogador.getId(), STATUS_ACEITO, agora);
    }

    @Transactional
    public void registrarExpiracao(UUID partidaId, UUID jogadorId) {
        Submissao.SubmissaoId id = new Submissao.SubmissaoId(partidaId, jogadorId);
        if (submissoes.findById(id).isPresent()) {
            return;
        }
        Participante participante = duels.participanteDe(partidaId, jogadorId);
        String texto = participante.getRascunhoTexto() == null ? "" : participante.getRascunhoTexto();
        Instant agora = clock.instant();
        String chave = "expiracao-" + partidaId + "-" + jogadorId;
        Submissao submissao = new Submissao(
            partidaId, jogadorId, texto, TextoUtil.contarLinhas(texto),
            TextoUtil.contarCaracteres(texto), agora, chave);
        submissoes.saveAndFlush(submissao);
        jobs.save(new JobCorrecao(
            partidaId, jogadorId, StatusJob.PENDING, 0, agora, agora, agora));
        Partida partida = duels.obter(partidaId);
        partida.setValeElo(false);
        partidas.save(partida);
        duels.registrarSubmissao(partidaId, jogadorId);
    }
}
