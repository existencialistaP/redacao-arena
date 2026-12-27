package com.redacaoarena.correction;

import com.redacaoarena.duel.CriterioResultadoView;
import com.redacaoarena.duel.Participante;
import com.redacaoarena.duel.ParticipanteRepository;
import com.redacaoarena.duel.ResultadoJogadorView;
import com.redacaoarena.duel.ResultadoPartidaProvider;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ResultadoProviderImpl implements ResultadoPartidaProvider {

    private final ParticipanteRepository participantes;
    private final SubmissaoRepository submissoes;
    private final AvaliacaoRepository avaliacoes;
    private final CriterioResultadoRepository criterios;

    public ResultadoProviderImpl(
        ParticipanteRepository participantes,
        SubmissaoRepository submissoes,
        AvaliacaoRepository avaliacoes,
        CriterioResultadoRepository criterios) {
        this.participantes = participantes;
        this.submissoes = submissoes;
        this.avaliacoes = avaliacoes;
        this.criterios = criterios;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ResultadoJogadorView> resultados(UUID partidaId) {
        List<Participante> lista = new ArrayList<>(participantes.findByPartidaId(partidaId));
        lista.sort(Comparator.comparingInt(Participante::getSlot));
        List<ResultadoJogadorView> saida = new ArrayList<>();
        for (Participante participante : lista) {
            UUID jogadorId = participante.getJogadorId();
            Submissao submissao = submissoes
                .findById(new Submissao.SubmissaoId(partidaId, jogadorId))
                .orElse(null);
            String texto = submissao == null ? "" : submissao.getTexto();
            int linhas = submissao == null ? 0 : submissao.getLinhasContadas();
            Avaliacao avaliacao = avaliacoes
                .findBySubmissaoPartidaIdAndSubmissaoJogadorId(partidaId, jogadorId)
                .orElse(null);
            if (avaliacao == null || avaliacao.getStatus() != StatusAvaliacao.CONCLUIDA) {
                saida.add(new ResultadoJogadorView(
                    jogadorId, texto, linhas, 0, 0, 0, false, List.of(),
                    null, null, null, null, List.of(), List.of(), List.of(), List.of()));
                continue;
            }
            List<CriterioResultadoView> criteriosView = criterios.findByAvaliacaoId(avaliacao.getId())
                .stream()
                .sorted(Comparator.comparing(CriterioResultado::getCriterioId))
                .map(c -> new CriterioResultadoView(
                    c.getCriterioId(),
                    c.getValor(),
                    c.getPontos(),
                    c.getMaximo(),
                    c.getJustificativa(),
                    paraLista(c.getEvidencias()),
                    c.getComoMelhorar()))
                .toList();
            saida.add(new ResultadoJogadorView(
                jogadorId,
                texto,
                linhas,
                avaliacao.getTotal(),
                avaliacao.getTotalMaximo(),
                avaliacao.getPercentual(),
                Boolean.TRUE.equals(avaliacao.getAnulada()),
                paraLista(avaliacao.getMotivosAnulacao()),
                avaliacao.getProvedor(),
                avaliacao.getModelo(),
                avaliacao.getConfianca(),
                avaliacao.getDiagnostico(),
                paraLista(avaliacao.getPontosFortes()),
                paraLista(avaliacao.getPontosFracos()),
                paraLista(avaliacao.getPlanoMelhoria()),
                criteriosView));
        }
        return saida;
    }

    private static List<String> paraLista(String[] valores) {
        return valores == null ? List.of() : Arrays.asList(valores);
    }
}
