package com.redacaoarena.rating;

import com.redacaoarena.theme.Modalidade;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RatingCriterioRepository extends JpaRepository<RatingCriterio, RatingCriterioId> {
    List<RatingCriterio> findByJogadorIdAndModalidade(UUID jogadorId, Modalidade modalidade);
}
