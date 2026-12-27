package com.redacaoarena.rating;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EloHistoricoRepository extends JpaRepository<EloHistorico, UUID> {
    List<EloHistorico> findByJogadorIdOrderByCriadoEmDesc(UUID jogadorId);
    boolean existsByPartidaIdAndTipo(UUID partidaId, TipoRating tipo);
}
