package com.ourmoments.place;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class GeocodeMaintenance {

    private final GeocodeWorker worker;
    private final boolean enabled;

    public GeocodeMaintenance(GeocodeWorker worker, @Value("${app.photo-worker-enabled:true}") boolean enabled) {
        this.worker = worker;
        this.enabled = enabled;
    }

    @Scheduled(fixedDelay = 1000)
    public void process() {
        if (enabled) {
            worker.processNext();
        }
    }
}
