package com.redacaoarena.correction;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AvaliacaoRepository extends JpaRepository<Avaliacao, UUID> {
    Optional<Avaliacao> findBySubmissaoPartidaIdAndSubmissaoJogadorId(UUID partidaId, UUID jogadorId);
    List<Avaliacao> findBySubmissaoPartidaId(UUID partidaId);
    boolean existsBySubmissaoPartidaIdAndSubmissaoJogadorId(UUID partidaId, UUID jogadorId);
}
