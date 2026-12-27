package com.redacaoarena.matchmaking;

import com.redacaoarena.common.ApiException;
import com.redacaoarena.player.Jogador;
import com.redacaoarena.player.JogadorAtualResolver;
import com.redacaoarena.theme.Modalidade;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/matchmaking")
public class MatchmakingController {

    private final MatchmakingService matchmaking;
    private final JogadorAtualResolver jogadorAtual;

    public MatchmakingController(
        MatchmakingService matchmaking,
        JogadorAtualResolver jogadorAtual) {
        this.matchmaking = matchmaking;
        this.jogadorAtual = jogadorAtual;
    }

    public record FilaRequest(String modalidade) {}
    public record FilaView(String status, UUID partidaId) {}
    public record StatusView(boolean naFila, UUID partidaId) {}

    @PostMapping("/queue")
    public FilaView entrar(
        @RequestBody(required = false) FilaRequest req,
        HttpServletRequest http) {
        Jogador jogador = jogadorAtual.resolver(http);
        Modalidade modalidade = parseModalidade(req == null ? null : req.modalidade());
        UUID partidaId = matchmaking.entrar(jogador, modalidade);
        return new FilaView(partidaId == null ? "NA_FILA" : "PAREADO", partidaId);
    }

    @PostMapping("/queue/heartbeat")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void heartbeat(
        @RequestBody(required = false) FilaRequest req,
        HttpServletRequest http) {
        Jogador jogador = jogadorAtual.resolver(http);
        Modalidade modalidade = parseModalidade(req == null ? null : req.modalidade());
        if (!matchmaking.heartbeat(jogador.getId(), modalidade)) {
            throw ApiException.conflito("NAO_NA_FILA", "Jogador não está na fila");
        }
    }

    @DeleteMapping("/queue")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void sair(
        @RequestParam(name = "modalidade", required = false) String modalidade,
        HttpServletRequest http) {
        Jogador jogador = jogadorAtual.resolver(http);
        matchmaking.sair(jogador.getId(), parseModalidade(modalidade));
    }

    @GetMapping("/status")
    public StatusView status(HttpServletRequest http) {
        Jogador jogador = jogadorAtual.resolver(http);
        MatchmakingService.StatusFila status = matchmaking.status(jogador.getId());
        return new StatusView(status.naFila(), status.partidaId());
    }

    private Modalidade parseModalidade(String valor) {
        if (valor == null) {
            return Modalidade.ENEM;
        }
        try {
            return Modalidade.valueOf(valor.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.naoProcessavel("MODALIDADE_INVALIDA", "Modalidade inválida: " + valor);
        }
    }
}
