package com.redacaoarena.rating;

import com.redacaoarena.common.ApiException;
import com.redacaoarena.player.Jogador;
import com.redacaoarena.player.JogadorAtualResolver;
import com.redacaoarena.player.JogadorRepository;
import com.redacaoarena.theme.Modalidade;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RatingController {

    private final RatingService rating;
    private final JogadorAtualResolver jogadorAtual;
    private final EloRepository elos;
    private final JogadorRepository jogadores;

    public RatingController(RatingService rating, JogadorAtualResolver jogadorAtual,
                            EloRepository elos, JogadorRepository jogadores) {
        this.rating = rating;
        this.jogadorAtual = jogadorAtual;
        this.elos = elos;
        this.jogadores = jogadores;
    }

    public record HistoricoView(
        UUID partidaId,
        String modalidade,
        String tipo,
        String criterioId,
        double ratingAntes,
        double ratingDepois,
        double delta,
        String resultado,
        Instant criadoEm) {}

    public record LeaderboardView(
        UUID jogadorId,
        String nickname,
        double rating,
        int partidas,
        boolean provisorio) {}

    @GetMapping("/api/players/me/rating")
    public RatingService.RatingJogadorView meuRating(
            @RequestParam(required = false) String modalidade,
            HttpServletRequest req) {
        Jogador jogador = jogadorAtual.resolver(req);
        return rating.meuRating(jogador.getId(), parseModalidade(modalidade));
    }

    @GetMapping("/api/players/me/history")
    public List<HistoricoView> historico(HttpServletRequest req) {
        Jogador jogador = jogadorAtual.resolver(req);
        return rating.historico(jogador.getId()).stream()
            .map(h -> new HistoricoView(
                h.getPartidaId(),
                h.getModalidade().name(),
                h.getTipo().name(),
                h.getCriterioId(),
                h.getRatingAntes(),
                h.getRatingDepois(),
                h.getDelta(),
                h.getResultado().name(),
                h.getCriadoEm()))
            .toList();
    }

    @GetMapping("/api/leaderboard")
    public List<LeaderboardView> leaderboard(@RequestParam(required = false) String modalidade) {
        Modalidade m = parseModalidade(modalidade);
        List<Elo> ranking = elos.findByModalidadeOrderByRatingDesc(m);
        List<UUID> ids = ranking.stream().map(Elo::getJogadorId).toList();
        Map<UUID, Jogador> porId = jogadores.findAllById(ids).stream()
            .collect(Collectors.toMap(Jogador::getId, j -> j));
        return ranking.stream()
            .limit(100)
            .map(e -> {
                Jogador j = porId.get(e.getJogadorId());
                String nickname = j == null ? "jogador" : j.getNickname();
                return new LeaderboardView(e.getJogadorId(), nickname, e.getRating(),
                    e.getPartidas(), e.getPartidas() < RatingService.MINIMO_PROVISORIO);
            })
            .toList();
    }

    private static Modalidade parseModalidade(String raw) {
        if (raw == null || raw.isBlank()) {
            return Modalidade.ENEM;
        }
        try {
            return Modalidade.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.naoProcessavel("MODALIDADE_INVALIDA",
                "Modalidade inválida: " + raw);
        }
    }
}
