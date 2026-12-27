package com.redacaoarena.duel;

import java.util.UUID;

public interface ExpiracaoEscritaHandler {
    void aoExpirar(UUID partidaId, UUID jogadorId);
}
