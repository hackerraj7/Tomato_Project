package com.tomato.rider.service;

import com.tomato.rider.repository.RiderLocationHistoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Retention policy helper to prune old GPS history pings so the table remains bounded.
 * Invoke on a schedule in production or via maintenance task.
 */
@Component
public class RiderLocationRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(RiderLocationRetentionJob.class);

    private final RiderLocationHistoryRepository historyRepository;
    private final long retentionHours;

    public RiderLocationRetentionJob(
            RiderLocationHistoryRepository historyRepository,
            @Value("${app.rider.location-retention-hours:24}") long retentionHours
    ) {
        this.historyRepository = historyRepository;
        this.retentionHours = retentionHours;
    }

    @Transactional
    public int pruneExpiredHistory() {
        Instant cutoff = Instant.now().minus(retentionHours, ChronoUnit.HOURS);
        int removed = historyRepository.deleteOlderThan(cutoff);
        if (removed > 0) {
            log.info("Pruned {} rider GPS history rows older than {}h.", removed, retentionHours);
        }
        return removed;
    }
}
