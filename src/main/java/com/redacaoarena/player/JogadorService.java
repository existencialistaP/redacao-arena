package com.redacaoarena.player;

import com.redacaoarena.common.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JogadorService {

    public record JogadorComToken(Jogador jogador, String token) {}

    private final JogadorRepository jogadores;

    public JogadorService(JogadorRepository jogadores) {
        this.jogadores = jogadores;
    }

    @Transactional
    public JogadorComToken criar(String nickname) {
        String limpo = nickname == null ? "" : nickname.trim();
        if (limpo.length() < 2 || limpo.length() > 40) {
            throw ApiException.naoProcessavel("VALIDACAO",
                "Nickname deve ter entre 2 e 40 caracteres");
        }
        String lower = limpo.toLowerCase(Locale.ROOT);
        if (jogadores.existsByNicknameLower(lower)) {
            throw ApiException.conflito("NICKNAME_EM_USO", "Nickname já está em uso");
        }
        String token = UUID.randomUUID().toString();
        Jogador jogador = jogadores.save(new Jogador(limpo, lower, hashToken(token)));
        return new JogadorComToken(jogador, token);
    }

    @Transactional(readOnly = true)
    public Jogador buscarPorToken(String token) {
        if (token == null || token.isBlank()) {
            throw ApiException.naoAutorizado("Token inválido");
        }
        return jogadores.findByDeviceTokenHash(hashToken(token))
            .orElseThrow(() -> ApiException.naoAutorizado("Token inválido"));
    }

    public static String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível", e);
        }
    }
}
