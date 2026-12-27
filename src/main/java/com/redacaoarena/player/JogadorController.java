package com.redacaoarena.player;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/players")
public class JogadorController {

    private final JogadorService jogadores;

    public JogadorController(JogadorService jogadores) {
        this.jogadores = jogadores;
    }

    public record CriarRequest(
        @NotBlank @Size(min = 2, max = 40) String nickname) {}

    public record JogadorResponse(UUID id, String nickname, String token) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JogadorResponse criar(@Valid @RequestBody CriarRequest req) {
        JogadorService.JogadorComToken criado = jogadores.criar(req.nickname());
        return new JogadorResponse(criado.jogador().getId(), criado.jogador().getNickname(), criado.token());
    }
}
