package com.ourmoments.place;

import com.ourmoments.photo.Photo;
import com.ourmoments.photo.PhotoMetadata;
import com.ourmoments.photo.PhotoMetadataRepository;
import com.ourmoments.photo.PhotoProcessingJob;
import com.ourmoments.photo.PhotoProcessingJobRepository;
import com.ourmoments.photo.PhotoRepository;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GeocodeWorker {

    private static final Logger log = LoggerFactory.getLogger(GeocodeWorker.class);

    private final PhotoProcessingJobRepository jobs;
    private final PhotoRepository photos;
    private final PhotoMetadataRepository metadata;
    private final PlaceService places;
    private final GeocodeClient client;
    private Instant lastCall = Instant.EPOCH;

    public GeocodeWorker(
            PhotoProcessingJobRepository jobs,
            PhotoRepository photos,
            PhotoMetadataRepository metadata,
            PlaceService places,
            GeocodeClient client) {
        this.jobs = jobs;
        this.photos = photos;
        this.metadata = metadata;
        this.places = places;
        this.client = client;
    }

    @Transactional
    public synchronized boolean processNext() {
        Instant now = Instant.now();
        if (client.configured() && Duration.between(lastCall, now).toMillis() < 1000) {
            return false;
        }
        var pending = jobs.nextPending("GEOCODE", now, PageRequest.of(0, 1));
        if (pending.isEmpty()) {
            return false;
        }
        PhotoProcessingJob job = pending.get(0);
        job.setStatus("RUNNING");
        job.setLockedAt(now);
        Photo photo = photos.findById(job.getPhotoId()).orElse(null);
        PhotoMetadata meta = photo == null ? null : metadata.findById(photo.getId()).orElse(null);
        if (photo == null || meta == null || !Geo.valid(meta.getGpsLatitude(), meta.getGpsLongitude())) {
            finish(job);
            return true;
        }
        var cached = places.lookup(meta.getGpsLatitude(), meta.getGpsLongitude());
        if (cached != null) {
            places.applyCache(photo.getId(), cached);
            finish(job);
            log.info("geocode.finished cacheHit=true providerConfigured={}", client.configured());
            return true;
        }
        if (!client.configured()) {
            finish(job);
            log.info("geocode.finished cacheHit=false providerConfigured=false");
            return true;
        }
        lastCall = Instant.now();
        try {
            GeocodeClient.GeocodeResult result = client.reverse(meta.getGpsLatitude(), meta.getGpsLongitude());
            if (result != null) {
                GeocodeCache stored = places.store(result, meta.getGpsLatitude(), meta.getGpsLongitude());
                places.applyCache(photo.getId(), stored);
            }
            finish(job);
            log.info("geocode.finished cacheHit=false providerConfigured=true");
            return true;
        } catch (RuntimeException exception) {
            log.info("geocode.failed reason=provider_error");
            retry(job);
            return true;
        }
    }

    private static void finish(PhotoProcessingJob job) {
        job.setStatus("DONE");
        job.setLockedAt(null);
        job.setLastError(null);
    }

    private static void retry(PhotoProcessingJob job) {
        int attempts = job.getAttempts() + 1;
        job.setAttempts(attempts);
        job.setLockedAt(null);
        job.setLastError("GEOCODER_UNAVAILABLE");
        if (attempts >= 3) {
            job.setStatus("FAILED");
        } else {
            job.setStatus("PENDING");
            job.setAvailableAt(Instant.now().plus(Duration.ofMinutes(attempts == 1 ? 1 : 5)));
        }
    }
}
