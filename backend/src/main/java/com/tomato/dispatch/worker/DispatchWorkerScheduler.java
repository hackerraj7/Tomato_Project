package com.tomato.dispatch.worker;

import com.tomato.dispatch.config.DispatchProperties;
import com.tomato.dispatch.service.DispatchService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Background dispatch worker polling transactional outbox rows and expiring timed-out offers.
 * Disabled in isolated test profile so tests drive timing deterministically.
 */
@Component
public class DispatchWorkerScheduler {

    private static final Logger log = LoggerFactory.getLogger(DispatchWorkerScheduler.class);

    private final DispatchService dispatchService;
    private final DispatchProperties props;

    public DispatchWorkerScheduler(DispatchService dispatchService, DispatchProperties props) {
        this.dispatchService = dispatchService;
        this.props = props;
    }

    @Scheduled(fixedDelayString = "${app.dispatch.outbox-poll-ms:2000}")
    public void pollOutbox() {
        if (!props.schedulerEnabled()) return;
        try {
            int count = dispatchService.processPendingOutbox();
            if (count > 0) {
                log.info("Dispatch worker processed {} pending outbox event(s).", count);
            }
        } catch (Exception ex) {
            log.error("Dispatch outbox worker error: {}", ex.getMessage(), ex);
        }
    }

    @Scheduled(fixedDelayString = "${app.dispatch.expiry-poll-ms:3000}")
    public void sweepExpiredOffers() {
        if (!props.schedulerEnabled()) return;
        try {
            int count = dispatchService.expireStaleOffers();
            if (count > 0) {
                log.info("Dispatch expiry worker expired {} stale offer(s).", count);
            }
        } catch (Exception ex) {
            log.error("Dispatch expiry worker error: {}", ex.getMessage(), ex);
        }
    }
}
