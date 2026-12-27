package com.redacaoarena.correction;

import com.redacaoarena.player.Jogador;
import com.redacaoarena.player.JogadorAtualResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/duels")
public class CorrecaoController {

    private final SubmissaoService submissoes;
    private final JogadorAtualResolver jogadorAtual;

    public CorrecaoController(SubmissaoService submissoes, JogadorAtualResolver jogadorAtual) {
        this.submissoes = submissoes;
        this.jogadorAtual = jogadorAtual;
    }

    public record SubmitRequest(@NotNull String texto) {}

    @PostMapping("/{id}/submit")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public SubmissaoService.Aceite submit(
        @PathVariable UUID id,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody SubmitRequest req,
        HttpServletRequest http) {
        Jogador jogador = jogadorAtual.resolver(http);
        return submissoes.enviar(id, jogador, idempotencyKey, req.texto());
    }
}
