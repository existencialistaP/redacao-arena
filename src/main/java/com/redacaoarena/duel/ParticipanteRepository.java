package com.redacaoarena.duel;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ParticipanteRepository extends JpaRepository<Participante, Participante.ParticipanteId> {
    List<Participante> findByPartidaId(UUID partidaId);
    Optional<Participante> findByPartidaIdAndJogadorId(UUID partidaId, UUID jogadorId);
    long countByPartidaId(UUID partidaId);
}
