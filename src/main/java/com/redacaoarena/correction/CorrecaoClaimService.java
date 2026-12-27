package com.redacaoarena.correction;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CorrecaoClaimService {

    private final JobCorrecaoRepository jobs;
    private final Clock clock;

    public CorrecaoClaimService(JobCorrecaoRepository jobs, Clock clock) {
        this.jobs = jobs;
        this.clock = clock;
    }

    @Transactional
    public Optional<JobCorrecao> claim() {
        Optional<UUID> id = jobs.claimOneAvailable();
        if (id.isEmpty()) {
            return Optional.empty();
        }
        JobCorrecao job = jobs.findById(id.get()).orElse(null);
        if (job == null) {
            return Optional.empty();
        }
        job.setStatus(StatusJob.RUNNING);
        job.setAtualizadoEm(clock.instant());
        jobs.saveAndFlush(job);
        return Optional.of(job);
    }
}
