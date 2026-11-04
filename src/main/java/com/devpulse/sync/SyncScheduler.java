package com.devpulse.sync;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs a sync automatically: first shortly after startup, then every hour (configurable).
 *
 * "fixedDelay" means the next sync starts an interval after the previous one FINISHES, so a slow
 * sync can never overlap the next one. Set devpulse.sync.enabled=false to turn this off
 * (the tests do, so they never call GitHub).
 */
@Component
@ConditionalOnProperty(name = "devpulse.sync.enabled", havingValue = "true", matchIfMissing = true)
public class SyncScheduler {

    private static final Logger log = LoggerFactory.getLogger(SyncScheduler.class);

    private final SyncService sync;

    public SyncScheduler(SyncService sync) {
        this.sync = sync;
    }

    @Scheduled(initialDelayString = "${devpulse.sync.initial-delay:PT1M}",
               fixedDelayString = "${devpulse.sync.interval:PT1H}")
    public void scheduledSync() {
        try {
            sync.syncAll();
        } catch (SyncInProgressException e) {
            log.info("Scheduled sync skipped: a manual sync is already running");
        } catch (RuntimeException e) {
            // Log and carry on: the next scheduled run will try again.
            log.error("Scheduled sync failed", e);
        }
    }
}
