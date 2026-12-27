package com.redacaoarena.correction;

import com.redacaoarena.duel.ExpiracaoEscritaHandler;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class ExpiracaoHandlerImpl implements ExpiracaoEscritaHandler {

    private final SubmissaoService submissoes;

    public ExpiracaoHandlerImpl(SubmissaoService submissoes) {
        this.submissoes = submissoes;
    }

    @Override
    public void aoExpirar(UUID partidaId, UUID jogadorId) {
        submissoes.registrarExpiracao(partidaId, jogadorId);
    }
}
