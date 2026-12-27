package com.redacaoarena.correction;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface JobCorrecaoRepository extends JpaRepository<JobCorrecao, UUID> {

    long countByStatus(StatusJob status);

    @Query(value =
        "SELECT id FROM job_correcao "
            + "WHERE status = 'PENDING' AND proxima_tentativa_em <= now() "
            + "ORDER BY proxima_tentativa_em ASC LIMIT 1 FOR UPDATE SKIP LOCKED",
        nativeQuery = true)
    Optional<UUID> claimOneAvailable();
}
