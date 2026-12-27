package com.redacaoarena.player;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

@Component
public class JogadorAtualResolver {

    private final JogadorService jogadores;

    public JogadorAtualResolver(JogadorService jogadores) {
        this.jogadores = jogadores;
    }

    public Jogador resolver(HttpServletRequest req) {
        return jogadores.buscarPorToken(req.getHeader("X-Player-Token"));
    }
}
