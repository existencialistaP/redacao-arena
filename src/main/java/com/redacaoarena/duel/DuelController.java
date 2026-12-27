package com.redacaoarena.duel;

import com.redacaoarena.common.ApiException;
import com.redacaoarena.player.Jogador;
import com.redacaoarena.player.JogadorAtualResolver;
import com.redacaoarena.theme.Modalidade;
import com.redacaoarena.theme.TextoUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/duels")
public class DuelController {

    private final DuelService duels;
    private final JogadorAtualResolver jogadorAtual;

    public DuelController(DuelService duels, JogadorAtualResolver jogadorAtual) {
        this.duels = duels;
        this.jogadorAtual = jogadorAtual;
    }

    public record CriarSalaRequest(String modalidade) {}
    public record CriacaoView(UUID id, String codigoSala, String modalidade, String status) {}
    public record DraftRequest(@NotNull String texto) {}
    public record DraftView(Instant atualizadoEm, int linhas) {}

    @PostMapping("/private")
    @ResponseStatus(HttpStatus.CREATED)
    public CriacaoView criarSala(
        @RequestBody(required = false) CriarSalaRequest req,
        HttpServletRequest http) {
        Jogador jogador = jogadorAtual.resolver(http);
        Modalidade modalidade = parseModalidade(req == null ? null : req.modalidade());
        Partida partida = duels.criarSalaPrivada(jogador, modalidade);
        return new CriacaoView(
            partida.getId(), partida.getCodigoSala(),
            partida.getModalidade().getId(), partida.getStatus().name());
    }

    @PostMapping("/private/{codigo}/join")
    public DuelService.SnapshotPartida entrar(
        @PathVariable String codigo,
        HttpServletRequest http) {
        Jogador jogador = jogadorAtual.resolver(http);
        Partida partida = duels.entrarSalaPrivada(codigo, jogador);
        return duels.snapshot(partida.getId(), jogador);
    }

    @GetMapping("/{id}")
    public DuelService.SnapshotPartida obter(@PathVariable UUID id, HttpServletRequest http) {
        Jogador jogador = jogadorAtual.resolver(http);
        return duels.snapshot(id, jogador);
    }

    @PatchMapping("/{id}/draft")
    public DraftView salvarRascunho(
        @PathVariable UUID id,
        @Valid @RequestBody DraftRequest req,
        HttpServletRequest http) {
        Jogador jogador = jogadorAtual.resolver(http);
        Participante participante = duels.salvarRascunho(id, jogador.getId(), req.texto());
        return new DraftView(
            participante.getRascunhoAtualizadoEm(),
            TextoUtil.contarLinhas(participante.getRascunhoTexto()));
    }

    @DeleteMapping("/{id}/leave")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void sair(@PathVariable UUID id, HttpServletRequest http) {
        Jogador jogador = jogadorAtual.resolver(http);
        duels.abandonar(id, jogador.getId());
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
