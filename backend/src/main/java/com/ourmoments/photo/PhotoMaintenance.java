package com.ourmoments.photo;

import java.io.IOException;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class PhotoMaintenance {

    private final PhotoProcessor processor;
    private final boolean enabled;

    public PhotoMaintenance(PhotoProcessor processor, @Value("${app.photo-worker-enabled:true}") boolean enabled) {
        this.processor = processor;
        this.enabled = enabled;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void releaseStaleLocks() {
        if (enabled) {
            processor.releaseStaleLocks();
        }
    }

    @Scheduled(fixedDelay = 2000)
    public void process() {
        if (enabled) {
            processor.processNext();
        }
    }

    @Scheduled(cron = "0 20 4 * * *")
    public void nightly() {
        if (!enabled) {
            return;
        }
        processor.purgeExpired(Instant.now());
        try {
            processor.quarantineOrphans(Instant.now());
        } catch (IOException ignored) {
            // 다음 점검에서 다시 본다.
        }
    }
}
