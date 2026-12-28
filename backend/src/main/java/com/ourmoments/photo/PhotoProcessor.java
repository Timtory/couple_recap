package com.ourmoments.photo;

import com.ourmoments.place.PlaceService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PhotoProcessor {

    private final PhotoRepository photos;
    private final PhotoMetadataRepository metadataRepository;
    private final PhotoProcessingJobRepository jobs;
    private final PhotoStorage storage;
    private final PlaceService places;

    public PhotoProcessor(
            PhotoRepository photos,
            PhotoMetadataRepository metadataRepository,
            PhotoProcessingJobRepository jobs,
            PhotoStorage storage,
            PlaceService places) {
        this.photos = photos;
        this.metadataRepository = metadataRepository;
        this.jobs = jobs;
        this.storage = storage;
        this.places = places;
    }

    @Transactional
    public void releaseStaleLocks() {
        Instant cutoff = Instant.now().minus(Duration.ofMinutes(15));
        for (PhotoProcessingJob job : jobs.findAll()) {
            if ("RUNNING".equals(job.getStatus()) && job.getLockedAt() != null && job.getLockedAt().isBefore(cutoff)) {
                job.setStatus("PENDING");
                job.setLockedAt(null);
            }
        }
    }

    @Transactional
    public boolean processNext() {
        List<PhotoProcessingJob> pending = jobs.nextPending("DERIVATIVE", Instant.now(), PageRequest.of(0, 1));
        if (pending.isEmpty()) {
            return false;
        }
        PhotoProcessingJob job = pending.get(0);
        job.setStatus("RUNNING");
        job.setLockedAt(Instant.now());
        Photo photo = photos.findById(job.getPhotoId()).orElseThrow();
        photo.setStatus("PROCESSING");
        try {
            apply(photo);
            job.setStatus("DONE");
            job.setLockedAt(null);
            job.setLastError(null);
            return true;
        } catch (IOException exception) {
            recordFailure(job, photo, code(exception));
            return true;
        } catch (RuntimeException exception) {
            recordFailure(job, photo, "DERIVATIVE_FAILED");
            return true;
        }
    }

    @Transactional
    public int purgeExpired(Instant now) {
        List<Photo> expired = photos.findByDeletedAtBefore(now.minus(Duration.ofDays(30)));
        for (Photo photo : expired) {
            storage.deleteQuietly(photo.getOriginalPath());
            storage.deleteQuietly(photo.getPreviewPath());
            storage.deleteQuietly(photo.getThumbnailPath());
            photos.delete(photo);
        }
        return expired.size();
    }

    public int quarantineOrphans(Instant now) throws IOException {
        Set<String> known = new HashSet<>(photos.originalPaths());
        Path couples = storage.resolve("couples");
        if (!Files.isDirectory(couples)) {
            return 0;
        }
        int moved = 0;
        try (var walk = Files.walk(couples)) {
            for (Path path : walk.filter(Files::isRegularFile).toList()) {
                String normalized = path.toString().replace('\\', '/');
                if (!normalized.contains("/originals/")) {
                    continue;
                }
                if (Files.getLastModifiedTime(path).toInstant().isAfter(now.minus(Duration.ofHours(24)))) {
                    continue;
                }
                String relative = storage.resolve("couples").getParent().relativize(path).toString().replace('\\', '/');
                if (known.contains(relative)) {
                    continue;
                }
                if (path.getParent() == null || path.getParent().getParent() == null
                        || path.getParent().getParent().getParent() == null
                        || path.getParent().getParent().getParent().getParent() == null) {
                    continue;
                }
                Path coupleDir = path.getParent().getParent().getParent().getParent();
                Path quarantine = coupleDir.resolve("quarantine").resolve(path.getFileName());
                Files.createDirectories(quarantine.getParent());
                Files.move(path, quarantine, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                moved++;
            }
        }
        return moved;
    }

    private void apply(Photo photo) throws IOException {
        PhotoMetadata metadata = metadataRepository.findById(photo.getId()).orElseThrow();
        Path original = storage.resolve(photo.getOriginalPath());
        ExifReader.Snapshot exif = ExifReader.read(original);
        if ("NONE".equals(metadata.getTakenSource()) && exif.takenAt() != null) {
            metadata.setTakenAtLocal(exif.takenAt());
            metadata.setTakenSource("EXIF");
            photo.setTakenOn(exif.takenAt().toLocalDate());
            photo.setCountedOn(exif.takenAt().toLocalDate());
        }
        if ("NONE".equals(metadata.getGpsSource()) && exif.latitude() != null && exif.longitude() != null) {
            metadata.setGpsLatitude(exif.latitude());
            metadata.setGpsLongitude(exif.longitude());
            metadata.setGpsSource("EXIF");
        }
        metadata.setCameraMake(exif.cameraMake());
        metadata.setCameraModel(exif.cameraModel());
        metadata.setOrientation(exif.orientation());
        metadata.setExifJson(exif.exifJson());
        String preview = sibling(photo.getOriginalPath(), "previews", ".jpg");
        String thumbnail = sibling(photo.getOriginalPath(), "thumbnails", ".webp");
        DerivativeWriter.Decoded decoded = DerivativeWriter.write(
                original, kind(photo.getMimeType()), metadata.getOrientation(), storage.resolve(preview), storage.resolve(thumbnail));
        metadata.setWidth(decoded.width());
        metadata.setHeight(decoded.height());
        photo.setPreviewPath(preview);
        photo.setThumbnailPath(thumbnail);
        places.syncPhoto(photo, metadata, false);
        photo.setStatus("READY");
    }

    private void recordFailure(PhotoProcessingJob job, Photo photo, String code) {
        int attempts = job.getAttempts() + 1;
        job.setAttempts(attempts);
        job.setLockedAt(null);
        job.setLastError(code);
        if (attempts >= 3) {
            job.setStatus("FAILED");
            photo.setStatus("FAILED");
        } else {
            job.setStatus("PENDING");
            job.setAvailableAt(Instant.now().plus(Duration.ofMinutes(attempts == 1 ? 1 : 5)));
            photo.setStatus("STORED");
        }
    }

    private static ImageKinds kind(String mime) {
        return switch (mime) {
            case "image/png" -> ImageKinds.PNG;
            case "image/webp" -> ImageKinds.WEBP;
            case "image/heic" -> ImageKinds.HEIC;
            default -> ImageKinds.JPEG;
        };
    }

    private static String code(IOException exception) {
        String message = exception.getMessage();
        if (message != null && (message.startsWith("HEIC") || message.equals("WEBP_ENCODER_UNAVAILABLE") || message.equals("DECODE_FAILED"))) {
            return message;
        }
        return "DERIVATIVE_FAILED";
    }

    private static String sibling(String original, String folder, String extension) {
        return original.replace("/originals/", "/" + folder + "/").replaceAll("\\.[^.]+$", extension);
    }

    @Transactional
    public void retry(UUID photoId) {
        jobs.findAll().stream()
                .filter(job -> job.getPhotoId().equals(photoId) && "DERIVATIVE".equals(job.getJobType()))
                .findFirst()
                .ifPresent(job -> {
                    job.setStatus("PENDING");
                    job.setAttempts(0);
                    job.setAvailableAt(Instant.now());
                    job.setLastError(null);
                    job.setLockedAt(null);
                });
        photos.findById(photoId).ifPresent(photo -> photo.setStatus("STORED"));
    }
}
