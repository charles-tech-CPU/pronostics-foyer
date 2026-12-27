package com.charles.pronostics.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Synchronisation reguliere (toutes les 10 minutes par defaut, app.sync.interval), la premiere peu apres le demarrage. */
@Component
@ConditionalOnProperty(value = "app.sync.enabled", havingValue = "true", matchIfMissing = true)
public class SyncScheduler {

    private final SyncService sync;

    public SyncScheduler(SyncService sync) {
        this.sync = sync;
    }

    @Scheduled(initialDelayString = "PT20S", fixedDelayString = "${app.sync.interval:PT10M}")
    public void run() {
        sync.syncAll();
    }
}
