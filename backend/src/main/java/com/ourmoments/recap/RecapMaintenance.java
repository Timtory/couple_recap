package com.ourmoments.recap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class RecapMaintenance {

    private final RecapService recaps;
    private final boolean enabled;

    public RecapMaintenance(RecapService recaps, @Value("${app.recap-scheduler-enabled:true}") boolean enabled) {
        this.recaps = recaps;
        this.enabled = enabled;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (enabled) {
            recaps.catchUpAll();
        }
    }

    @Scheduled(cron = "0 10 0 * * *", zone = "Asia/Seoul")
    public void nightly() {
        if (enabled) {
            recaps.catchUpAll();
        }
    }
}
