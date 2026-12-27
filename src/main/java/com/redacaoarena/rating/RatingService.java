package com.redacaoarena.rating;

import com.redacaoarena.theme.CriterioDef;
import com.redacaoarena.theme.Modalidade;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RatingService {

    public static final double RATING_INICIAL = 1200;
    public static final int MINIMO_PROVISORIO = 5;
    public static final int K_GLOBAL = 24;
    public static final int K_CRITERIO = 8;

    public record Aplicacao(
        UUID partidaId,
        Modalidade modalidade,
        UUID jogadorA,
        double percentualA,
        Map<String, Double> criterioPercentualA,
        UUID jogadorB,
        double percentualB,
        Map<String, Double> criterioPercentualB) {}

    public record RatingInfo(double rating, int partidas, boolean provisorio) {}

    public record CriterioInfo(String criterioId, double rating, int partidas, boolean provisorio) {}

    public record RatingJogadorView(
        UUID jogadorId,
        double global,
        int partidasGlobal,
        boolean provisorio,
        List<CriterioInfo> porCriterio) {}

    private final EloRepository elos;
    private final RatingCriterioRepository criterios;
    private final EloHistoricoRepository historicoRepo;

    public RatingService(EloRepository elos, RatingCriterioRepository criterios,
                         EloHistoricoRepository historicoRepo) {
        this.elos = elos;
        this.criterios = criterios;
        this.historicoRepo = historicoRepo;
    }

    @Transactional(readOnly = true)
    public RatingInfo ratingGlobal(UUID jogadorId, Modalidade modalidade) {
        return elos.findByJogadorIdAndModalidade(jogadorId, modalidade)
            .map(e -> new RatingInfo(e.getRating(), e.getPartidas(), ehProvisorio(e.getPartidas())))
            .orElse(new RatingInfo(RATING_INICIAL, 0, true));
    }

    @Transactional(readOnly = true)
    public RatingJogadorView meuRating(UUID jogadorId, Modalidade modalidade) {
        RatingInfo global = ratingGlobal(jogadorId, modalidade);
        Map<String, RatingCriterio> existentes = criterios
            .findByJogadorIdAndModalidade(jogadorId, modalidade).stream()
            .collect(Collectors.toMap(RatingCriterio::getCriterioId, c -> c));
        List<CriterioInfo> porCriterio = modalidade.getCriterios().stream()
            .map(def -> {
                RatingCriterio rc = existentes.get(def.id());
                if (rc == null) {
                    return new CriterioInfo(def.id(), RATING_INICIAL, 0, true);
                }
                return new CriterioInfo(def.id(), rc.getRating(), rc.getPartidas(),
                    ehProvisorio(rc.getPartidas()));
            })
            .toList();
        return new RatingJogadorView(jogadorId, global.rating(), global.partidas(),
            global.provisorio(), porCriterio);
    }

    @Transactional
    public void aplicar(Aplicacao ap) {
        if (historicoRepo.existsByPartidaIdAndTipo(ap.partidaId(), TipoRating.GLOBAL)) {
            return;
        }
        Modalidade modalidade = ap.modalidade();
        Elo eloA = carregarOuCriarElo(ap.jogadorA(), modalidade);
        Elo eloB = carregarOuCriarElo(ap.jogadorB(), modalidade);

        double antesA = eloA.getRating();
        double antesB = eloB.getRating();
        ResultadoPartida resultadoA = ResultadoPartida.doComparativo(ap.percentualA(), ap.percentualB());
        ResultadoPartida resultadoB = ResultadoPartida.doComparativo(ap.percentualB(), ap.percentualA());
        double depoisA = EloCalculator.novoRating(antesA, K_GLOBAL, score(resultadoA),
            EloCalculator.esperado(antesA, antesB));
        double depoisB = EloCalculator.novoRating(antesB, K_GLOBAL, score(resultadoB),
            EloCalculator.esperado(antesB, antesA));

        eloA.setRating(depoisA);
        eloA.setPartidas(eloA.getPartidas() + 1);
        eloB.setRating(depoisB);
        eloB.setPartidas(eloB.getPartidas() + 1);
        elos.save(eloA);
        elos.save(eloB);

        historicoRepo.save(novoHistorico(ap, ap.jogadorA(), TipoRating.GLOBAL, null,
            antesA, depoisA, resultadoA));
        historicoRepo.save(novoHistorico(ap, ap.jogadorB(), TipoRating.GLOBAL, null,
            antesB, depoisB, resultadoB));

        Map<String, RatingCriterio> critA = criterios
            .findByJogadorIdAndModalidade(ap.jogadorA(), modalidade).stream()
            .collect(Collectors.toMap(RatingCriterio::getCriterioId, c -> c));
        Map<String, RatingCriterio> critB = criterios
            .findByJogadorIdAndModalidade(ap.jogadorB(), modalidade).stream()
            .collect(Collectors.toMap(RatingCriterio::getCriterioId, c -> c));
        Map<String, Double> percA = ap.criterioPercentualA() == null ? Map.of() : ap.criterioPercentualA();
        Map<String, Double> percB = ap.criterioPercentualB() == null ? Map.of() : ap.criterioPercentualB();

        for (CriterioDef def : modalidade.getCriterios()) {
            String criterioId = def.id();
            double pA = percA.getOrDefault(criterioId, 0.0);
            double pB = percB.getOrDefault(criterioId, 0.0);
            RatingCriterio rcA = critA.computeIfAbsent(criterioId,
                id -> new RatingCriterio(ap.jogadorA(), modalidade, id, RATING_INICIAL, 0));
            RatingCriterio rcB = critB.computeIfAbsent(criterioId,
                id -> new RatingCriterio(ap.jogadorB(), modalidade, id, RATING_INICIAL, 0));

            double rcAntesA = rcA.getRating();
            double rcAntesB = rcB.getRating();
            ResultadoPartida resA = ResultadoPartida.doComparativo(pA, pB);
            ResultadoPartida resB = ResultadoPartida.doComparativo(pB, pA);
            double rcDepoisA = EloCalculator.novoRating(rcAntesA, K_CRITERIO, score(resA),
                EloCalculator.esperado(rcAntesA, rcAntesB));
            double rcDepoisB = EloCalculator.novoRating(rcAntesB, K_CRITERIO, score(resB),
                EloCalculator.esperado(rcAntesB, rcAntesA));

            rcA.setRating(rcDepoisA);
            rcA.setPartidas(rcA.getPartidas() + 1);
            rcB.setRating(rcDepoisB);
            rcB.setPartidas(rcB.getPartidas() + 1);
            criterios.save(rcA);
            criterios.save(rcB);

            historicoRepo.save(novoHistorico(ap, ap.jogadorA(), TipoRating.CRITERIO, criterioId,
                rcAntesA, rcDepoisA, resA));
            historicoRepo.save(novoHistorico(ap, ap.jogadorB(), TipoRating.CRITERIO, criterioId,
                rcAntesB, rcDepoisB, resB));
        }
    }

    @Transactional(readOnly = true)
    public List<EloHistorico> historico(UUID jogadorId) {
        return historicoRepo.findByJogadorIdOrderByCriadoEmDesc(jogadorId);
    }

    private Elo carregarOuCriarElo(UUID jogadorId, Modalidade modalidade) {
        return elos.findByJogadorIdAndModalidade(jogadorId, modalidade)
            .orElseGet(() -> new Elo(jogadorId, modalidade, RATING_INICIAL, 0));
    }

    private EloHistorico novoHistorico(Aplicacao ap, UUID jogadorId, TipoRating tipo,
                                       String criterioId, double antes, double depois,
                                       ResultadoPartida resultado) {
        return new EloHistorico(jogadorId, ap.partidaId(), ap.modalidade(), tipo, criterioId,
            antes, depois, EloCalculator.arredondar2(depois - antes), resultado);
    }

    private static double score(ResultadoPartida resultado) {
        return switch (resultado) {
            case VITORIA -> 1.0;
            case DERROTA -> 0.0;
            case EMPATE -> 0.5;
        };
    }

    private static boolean ehProvisorio(int partidas) {
        return partidas < MINIMO_PROVISORIO;
    }
}
