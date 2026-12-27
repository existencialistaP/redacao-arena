package com.redacaoarena.duel;

import java.util.List;
import java.util.UUID;

public interface ResultadoPartidaProvider {
    List<ResultadoJogadorView> resultados(UUID partidaId);
}
