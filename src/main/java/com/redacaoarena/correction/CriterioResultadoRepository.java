package com.redacaoarena.correction;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CriterioResultadoRepository
    extends JpaRepository<CriterioResultado, CriterioResultado.CriterioResultadoId> {
    List<CriterioResultado> findByAvaliacaoId(UUID avaliacaoId);
}
