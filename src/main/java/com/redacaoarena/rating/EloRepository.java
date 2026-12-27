package com.redacaoarena.rating;

import com.redacaoarena.theme.Modalidade;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EloRepository extends JpaRepository<Elo, EloId> {
    Optional<Elo> findByJogadorIdAndModalidade(UUID jogadorId, Modalidade modalidade);
    List<Elo> findByModalidadeOrderByRatingDesc(Modalidade modalidade);
}
