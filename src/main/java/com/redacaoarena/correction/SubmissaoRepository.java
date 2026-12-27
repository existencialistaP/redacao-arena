package com.redacaoarena.correction;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubmissaoRepository extends JpaRepository<Submissao, Submissao.SubmissaoId> {
    Optional<Submissao> findByIdempotencyKey(String idempotencyKey);
    List<Submissao> findByPartidaId(UUID partidaId);
}
