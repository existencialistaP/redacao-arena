package com.redacaoarena.duel;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PartidaRepository extends JpaRepository<Partida, UUID> {
    Optional<Partida> findByCodigoSala(String codigoSala);
    List<Partida> findByStatusAndDeadlineEscritaBefore(StatusPartida status, Instant instante);
    List<Partida> findByStatus(StatusPartida status);
}
