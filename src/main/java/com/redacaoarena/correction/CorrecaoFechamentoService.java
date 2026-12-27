package com.redacaoarena.correction;

import com.redacaoarena.duel.DuelEventService;
import com.redacaoarena.duel.DuelService;
import com.redacaoarena.duel.Partida;
import com.redacaoarena.duel.PartidaRepository;
import com.redacaoarena.duel.Participante;
import com.redacaoarena.duel.ParticipanteRepository;
import com.redacaoarena.duel.StatusPartida;
import com.redacaoarena.duel.StatusParticipante;
import com.redacaoarena.rating.RatingService;
import com.redacaoarena.rating.SimilaridadeTextual;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CorrecaoFechamentoService {

    private static final double LIMIAR_SUSPEITA = 0.8;

    private final DuelService duels;
    private final ParticipanteRepository participantes;
    private final SubmissaoRepository submissoes;
    private final AvaliacaoRepository avaliacoes;
    private final CriterioResultadoRepository criterios;
    private final PartidaRepository partidas;
    private final RatingService rating;
    private final DuelEventService eventos;
    private final MeterRegistry meterRegistry;

    public CorrecaoFechamentoService(
        DuelService duels,
        ParticipanteRepository participantes,
        SubmissaoRepository submissoes,
        AvaliacaoRepository avaliacoes,
        CriterioResultadoRepository criterios,
        PartidaRepository partidas,
        RatingService rating,
        DuelEventService eventos,
        MeterRegistry meterRegistry) {
        this.duels = duels;
        this.participantes = participantes;
        this.submissoes = submissoes;
        this.avaliacoes = avaliacoes;
        this.criterios = criterios;
        this.partidas = partidas;
        this.rating = rating;
        this.eventos = eventos;
        this.meterRegistry = meterRegistry;
    }

    private record DadosParticipante(String texto, double total, double percentual,
                                     Map<String, Double> criterioPercentual) {}

    @Transactional
    public void fecharSeCompleto(UUID partidaId) {
        Partida partida = duels.obter(partidaId);
        if (partida.getStatus() != StatusPartida.CORRECTING) {
            return;
        }
        List<Participante> lista = new ArrayList<>(participantes.findByPartidaId(partidaId));
        lista.sort(Comparator.comparingInt(Participante::getSlot));
        if (lista.size() != 2) {
            return;
        }
        if (lista.stream().anyMatch(p -> p.getStatus() != StatusParticipante.CORRIGIDO)) {
            return;
        }

        Participante pa = lista.get(0);
        Participante pb = lista.get(1);
        DadosParticipante a = carregar(partidaId, pa.getJogadorId());
        DadosParticipante b = carregar(partidaId, pb.getJogadorId());

        boolean suspeita = SimilaridadeTextual.ehSuspeita(a.texto(), b.texto(), LIMIAR_SUSPEITA);
        if (suspeita) {
            partida.setSuspeita(true);
            partidas.save(partida);
        }

        UUID vencedorId = null;
        if (a.percentual() > b.percentual()) {
            vencedorId = pa.getJogadorId();
        } else if (b.percentual() > a.percentual()) {
            vencedorId = pb.getJogadorId();
        }

        Partida finalizada = duels.finalizar(partidaId, vencedorId);
        if (finalizada.isValeElo() && !suspeita) {
            rating.aplicar(new RatingService.Aplicacao(
                partidaId,
                partida.getModalidade(),
                pa.getJogadorId(), a.percentual(), a.criterioPercentual(),
                pb.getJogadorId(), b.percentual(), b.criterioPercentual()));
        }

        meterRegistry.counter("duelos.finalizados").increment();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("vencedorId", vencedorId);
        payload.put("suspeita", suspeita);
        List<Map<String, Object>> placar = new ArrayList<>();
        placar.add(linhaPlacar(pa.getJogadorId(), a));
        placar.add(linhaPlacar(pb.getJogadorId(), b));
        payload.put("placar", placar);
        eventos.publicar(partidaId, "DuelFinished", payload);
    }

    private DadosParticipante carregar(UUID partidaId, UUID jogadorId) {
        String texto = submissoes
            .findById(new Submissao.SubmissaoId(partidaId, jogadorId))
            .map(Submissao::getTexto)
            .orElse("");
        double total = 0;
        double percentual = 0;
        Map<String, Double> mapa = new HashMap<>();
        Avaliacao avaliacao = avaliacoes
            .findBySubmissaoPartidaIdAndSubmissaoJogadorId(partidaId, jogadorId)
            .orElse(null);
        if (avaliacao != null) {
            total = avaliacao.getTotal();
            percentual = avaliacao.getPercentual();
            for (CriterioResultado cr : criterios.findByAvaliacaoId(avaliacao.getId())) {
                double p = cr.getMaximo() > 0 ? cr.getPontos() / cr.getMaximo() : 0.0;
                mapa.put(cr.getCriterioId(), p);
            }
        }
        return new DadosParticipante(texto, total, percentual, mapa);
    }

    private static Map<String, Object> linhaPlacar(UUID jogadorId, DadosParticipante dados) {
        Map<String, Object> linha = new LinkedHashMap<>();
        linha.put("jogadorId", jogadorId);
        linha.put("total", dados.total());
        linha.put("percentual", dados.percentual());
        return linha;
    }
}
