package com.ourmoments.photo;

import com.ourmoments.common.error.ApiException;
import com.ourmoments.common.security.CurrentUser;
import com.ourmoments.couple.Couple;
import com.ourmoments.couple.CoupleService;
import com.ourmoments.place.PlaceService;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class PhotoService {

    private static final UUID MAX_ID = UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff");

    private final PhotoRepository photos;
    private final PhotoMetadataRepository metadata;
    private final PhotoProcessingJobRepository jobs;
    private final PhotoLikeRepository likes;
    private final PhotoStorage storage;
    private final PhotoProcessor processor;
    private final CoupleService couples;
    private final PlaceService places;
    private final Clock clock;
    private final JdbcTemplate jdbc;

    public PhotoService(
            PhotoRepository photos,
            PhotoMetadataRepository metadata,
            PhotoProcessingJobRepository jobs,
            PhotoLikeRepository likes,
            PhotoStorage storage,
            PhotoProcessor processor,
            CoupleService couples,
            PlaceService places,
            Clock clock,
            JdbcTemplate jdbc) {
        this.photos = photos;
        this.metadata = metadata;
        this.jobs = jobs;
        this.likes = likes;
        this.storage = storage;
        this.processor = processor;
        this.couples = couples;
        this.places = places;
        this.clock = clock;
        this.jdbc = jdbc;
    }

    @Transactional
    public Object upload(CurrentUser current, MultipartFile file, LocalDate takenOn, String caption, BigDecimal latitude, BigDecimal longitude) {
        if (file == null || file.isEmpty()) {
            throw ApiException.validation("file", "사진을 선택해 주세요.");
        }
        Couple couple = couples.requireCouple(current);
        UUID userId = current.require().getId();
        UUID photoId = UUID.randomUUID();
        LocalDate uploadedOn = today(couple);
        PhotoStorage.StoredFile stored;
        try {
            stored = storage.writeOriginal(couple.getId(), photoId, file.getInputStream(), uploadedOn);
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "사진을 저장하지 못했습니다.");
        }
        var existing = photos.findByCoupleIdAndContentHash(couple.getId(), stored.sha256());
        if (existing.isPresent()) {
            storage.deleteQuietly(stored.relativePath());
            return new Duplicate(existing.get().getId());
        }
        String safeName = sanitize(file.getOriginalFilename());
        Photo photo = Photo.create(
                photoId,
                couple.getId(),
                userId,
                safeName,
                stored.sha256(),
                stored.byteSize(),
                stored.kind().mimeType(),
                stored.relativePath(),
                takenOn,
                takenOn == null ? uploadedOn : takenOn,
                blankToNull(caption));
        PhotoMetadata meta = PhotoMetadata.empty(photoId);
        if (takenOn != null) {
            meta.setTakenSource("MANUAL");
        }
        if (latitude != null && longitude != null) {
            meta.setGpsLatitude(latitude);
            meta.setGpsLongitude(longitude);
            meta.setGpsSource("MANUAL");
        }
        try {
            Photo saved = photos.save(photo);
            metadata.save(meta);
            jobs.save(PhotoProcessingJob.derivative(photoId, Instant.now()));
            if (latitude != null && longitude != null) {
                places.syncPhoto(saved, meta, true);
            }
        } catch (DataIntegrityViolationException exception) {
            storage.deleteQuietly(stored.relativePath());
            Photo raced = photos.findByCoupleIdAndContentHash(couple.getId(), stored.sha256()).orElseThrow();
            return new Duplicate(raced.getId());
        }
        return new Created(photoId, "STORED", false);
    }

    @Transactional(readOnly = true)
    public PhotoDetail get(CurrentUser current, UUID id) {
        Photo photo = visible(current, id);
        return detail(photo, current.require().getId());
    }

    @Transactional(readOnly = true)
    public PhotoPage list(CurrentUser current, String cursor, int limit, Integer year, Integer month, Boolean undatedOnly) {
        Couple couple = couples.requireCouple(current);
        int bounded = Math.min(Math.max(limit, 1), 60);
        Cursor parsed = Cursor.parse(cursor);
        List<Photo> collected;
        if (year != null || month != null || Boolean.TRUE.equals(undatedOnly)) {
            collected = filtered(couple.getId(), parsed, bounded, year, month, undatedOnly);
        } else {
            collected = new ArrayList<>();
            if (!parsed.undated()) {
                collected.addAll(photos.datedBefore(couple.getId(), parsed.date(), parsed.id(), PageRequest.of(0, bounded + 1)));
            }
            if (collected.size() <= bounded) {
                UUID undatedCursor = parsed.undated() ? parsed.id() : MAX_ID;
                collected.addAll(photos.undatedBefore(couple.getId(), undatedCursor, PageRequest.of(0, bounded + 1 - collected.size())));
            }
        }
        boolean more = collected.size() > bounded;
        if (more) {
            collected = collected.subList(0, bounded);
        }
        String next = null;
        if (more && !collected.isEmpty()) {
            Photo last = collected.get(collected.size() - 1);
            next = Cursor.format(last.getTakenOn(), last.getId());
        }
        UUID userId = current.require().getId();
        return new PhotoPage(collected.stream().map(photo -> card(photo, userId)).toList(), next);
    }

    private List<Photo> filtered(UUID coupleId, Cursor parsed, int bounded, Integer year, Integer month, Boolean undatedOnly) {
        if (Boolean.TRUE.equals(undatedOnly)) {
            return photos.undatedBefore(coupleId, parsed.undated() ? parsed.id() : MAX_ID, PageRequest.of(0, bounded + 1));
        }
        if (year == null || month == null || month < 1 || month > 12) {
            throw ApiException.validation("month", "연도와 월을 함께 지정해 주세요.");
        }
        LocalDate start = LocalDate.of(year, month, 1);
        LocalDate end = start.plusMonths(1);
        LocalDate date = parsed.undated() ? start : parsed.date();
        return photos.inTakenRange(coupleId, start, end, date, parsed.id(), PageRequest.of(0, bounded + 1));
    }

    @Transactional(readOnly = true)
    public List<PhotoCard> searchCaptions(CurrentUser current, String term, int limit) {
        Couple couple = couples.requireCouple(current);
        return photos.searchCaption(couple.getId(), term, PageRequest.of(0, limit)).stream()
                .map(photo -> card(photo, current.require().getId()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PhotoCard> recent(CurrentUser current, int limit) {
        Couple couple = couples.requireCouple(current);
        return photos.recent(couple.getId(), PageRequest.of(0, limit)).stream()
                .map(photo -> card(photo, current.require().getId()))
                .toList();
    }

    @Transactional(readOnly = true)
    public PhotoPage listByPlace(CurrentUser current, UUID placeId, String cursor, int limit) {
        Couple couple = couples.requireCouple(current);
        int bounded = Math.min(Math.max(limit, 1), 60);
        Cursor parsed = Cursor.parse(cursor);
        List<Photo> ranked = new ArrayList<>(photos.findByCoupleIdAndPlaceIdAndDeletedAtIsNull(couple.getId(), placeId));
        ranked.sort((left, right) -> {
            if (left.getTakenOn() == null && right.getTakenOn() == null) {
                return right.getId().compareTo(left.getId());
            }
            if (left.getTakenOn() == null) {
                return 1;
            }
            if (right.getTakenOn() == null) {
                return -1;
            }
            int byDate = right.getTakenOn().compareTo(left.getTakenOn());
            return byDate != 0 ? byDate : right.getId().compareTo(left.getId());
        });
        List<Photo> collected = new ArrayList<>();
        for (Photo photo : ranked) {
            if (!follows(photo, parsed)) {
                continue;
            }
            collected.add(photo);
            if (collected.size() > bounded) {
                break;
            }
        }
        boolean more = collected.size() > bounded;
        if (more) {
            collected = collected.subList(0, bounded);
        }
        String next = null;
        if (more && !collected.isEmpty()) {
            Photo last = collected.get(collected.size() - 1);
            next = Cursor.format(last.getTakenOn(), last.getId());
        }
        UUID userId = current.require().getId();
        return new PhotoPage(collected.stream().map(photo -> card(photo, userId)).toList(), next);
    }

    private static boolean follows(Photo photo, Cursor cursor) {
        if (!cursor.undated() && cursor.date().getYear() == 9999 && MAX_ID.equals(cursor.id())) {
            return true;
        }
        if (photo.getTakenOn() == null) {
            return cursor.undated() && photo.getId().compareTo(cursor.id()) < 0;
        }
        if (cursor.undated()) {
            return false;
        }
        int byDate = photo.getTakenOn().compareTo(cursor.date());
        if (byDate < 0) {
            return true;
        }
        return byDate == 0 && photo.getId().compareTo(cursor.id()) < 0;
    }

    @Transactional
    public PhotoDetail update(
            CurrentUser current,
            UUID id,
            String caption,
            LocalDate takenOn,
            Boolean clearTakenOn,
            BigDecimal latitude,
            BigDecimal longitude,
            Boolean clearLocation) {
        Photo photo = visible(current, id);
        PhotoMetadata meta = metadata.findById(id).orElseThrow();
        if (caption != null) {
            photo.setCaption(blankToNull(caption));
        }
        if (Boolean.TRUE.equals(clearTakenOn)) {
            photo.setTakenOn(null);
            photo.setCountedOn(today(couples.requireCouple(current)));
            meta.setTakenSource("MANUAL");
            meta.setTakenAtLocal(null);
        } else if (takenOn != null) {
            photo.setTakenOn(takenOn);
            photo.setCountedOn(takenOn);
            meta.setTakenSource("MANUAL");
        }
        if (Boolean.TRUE.equals(clearLocation)) {
            meta.setGpsLatitude(null);
            meta.setGpsLongitude(null);
            meta.setGpsSource("MANUAL");
            places.syncPhoto(photo, meta, true);
        } else if (latitude != null && longitude != null) {
            meta.setGpsLatitude(latitude);
            meta.setGpsLongitude(longitude);
            meta.setGpsSource("MANUAL");
            places.syncPhoto(photo, meta, true);
        } else if (Boolean.TRUE.equals(clearTakenOn) || takenOn != null) {
            places.syncPhoto(photo, meta, false);
        }
        return detail(photo, current.require().getId());
    }

    @Transactional
    public void hide(CurrentUser current, UUID id) {
        Photo photo = visible(current, id);
        photo.setDeletedAt(Instant.now(clock));
        photo.setDeletedBy(current.require().getId());
        jdbc.update("update memories set cover_photo_id = null where cover_photo_id = ?", photo.getId());
        jdbc.update(
                "update monthly_highlights set cover_photo_id = null, cover_selected_by_user = false where cover_photo_id = ?",
                photo.getId());
        places.refreshPlace(photo.getPlaceId());
    }

    @Transactional
    public void restore(CurrentUser current, UUID id) {
        Couple couple = couples.requireCouple(current);
        Photo photo = photos.findByIdAndCoupleId(id, couple.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "사진을 찾을 수 없습니다."));
        if (photo.getDeletedAt() == null) {
            return;
        }
        if (photo.getDeletedAt().isBefore(Instant.now(clock).minus(java.time.Duration.ofDays(30)))) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "사진을 찾을 수 없습니다.");
        }
        photo.setDeletedAt(null);
        photo.setDeletedBy(null);
        places.refreshPlace(photo.getPlaceId());
    }

    @Transactional
    public void like(CurrentUser current, UUID id, boolean on) {
        Photo photo = visible(current, id);
        UUID userId = current.require().getId();
        if (on) {
            if (!likes.existsByPhotoIdAndUserId(photo.getId(), userId)) {
                likes.save(new PhotoLike(photo.getId(), userId));
            }
        } else {
            likes.deleteByPhotoIdAndUserId(photo.getId(), userId);
        }
    }

    @Transactional
    public void retry(CurrentUser current, UUID id) {
        Photo photo = visible(current, id);
        if (!"FAILED".equals(photo.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_FAILED", "실패한 사진만 다시 처리할 수 있습니다.");
        }
        processor.retry(photo.getId());
    }

    @Transactional(readOnly = true)
    public StoredVariant file(CurrentUser current, UUID id, String variant) {
        Photo photo = visible(current, id);
        String relative = switch (variant) {
            case "thumbnail" -> photo.getThumbnailPath();
            case "preview" -> photo.getPreviewPath();
            case "original" -> photo.getOriginalPath();
            default -> null;
        };
        if (relative == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "사진을 찾을 수 없습니다.");
        }
        java.nio.file.Path path = storage.resolve(relative);
        if (!java.nio.file.Files.isRegularFile(path)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "사진을 찾을 수 없습니다.");
        }
        org.springframework.http.MediaType media = switch (variant) {
            case "thumbnail" -> org.springframework.http.MediaType.parseMediaType("image/webp");
            case "preview" -> org.springframework.http.MediaType.IMAGE_JPEG;
            default -> org.springframework.http.MediaType.parseMediaType(photo.getMimeType());
        };
        return new StoredVariant(new org.springframework.core.io.FileSystemResource(path), media, photo.getOriginalFilename(), "original".equals(variant));
    }

    public long likeCount(UUID photoId) {
        return likes.countByPhotoId(photoId);
    }

    public Photo visibleReady(UUID coupleId, UUID id) {
        Photo photo = photos.findByIdAndCoupleId(id, coupleId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "사진을 찾을 수 없습니다."));
        if (photo.getDeletedAt() != null || !"READY".equals(photo.getStatus())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "사진을 찾을 수 없습니다.");
        }
        return photo;
    }

    public Photo visible(CurrentUser current, UUID id) {
        Couple couple = couples.requireCouple(current);
        Photo photo = photos.findByIdAndCoupleId(id, couple.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "사진을 찾을 수 없습니다."));
        if (photo.getDeletedAt() != null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "사진을 찾을 수 없습니다.");
        }
        return photo;
    }

    public LocalDate today(Couple couple) {
        ZoneId zone;
        try {
            zone = ZoneId.of(couple.getTimezone());
        } catch (RuntimeException exception) {
            zone = ZoneId.of("Asia/Seoul");
        }
        return LocalDate.now(clock.withZone(zone));
    }

    private PhotoDetail detail(Photo photo, UUID userId) {
        PhotoMetadata meta = metadata.findById(photo.getId()).orElseGet(() -> PhotoMetadata.empty(photo.getId()));
        return new PhotoDetail(
                photo.getId(),
                photo.getStatus(),
                photo.getTakenOn(),
                photo.getCountedOn(),
                photo.getCaption(),
                photo.getOriginalFilename(),
                photo.getByteSize(),
                photo.getMimeType(),
                meta.getTakenAtLocal(),
                meta.getTakenSource(),
                meta.getGpsLatitude(),
                meta.getGpsLongitude(),
                meta.getGpsSource(),
                photo.getPlaceId(),
                meta.getCameraMake(),
                meta.getCameraModel(),
                meta.getWidth(),
                meta.getHeight(),
                likes.countByPhotoId(photo.getId()),
                likes.existsByPhotoIdAndUserId(photo.getId(), userId),
                photo.getCreatedAt(),
                jobs.findByPhotoId(photo.getId()).stream()
                        .map(PhotoProcessingJob::getLastError)
                        .filter(error -> error != null)
                        .findFirst()
                        .orElse(null));
    }

    private PhotoCard card(Photo photo, UUID userId) {
        return new PhotoCard(
                photo.getId(),
                photo.getStatus(),
                photo.getTakenOn(),
                photo.getCountedOn(),
                photo.getCaption(),
                photo.getThumbnailPath() != null,
                likes.countByPhotoId(photo.getId()),
                likes.existsByPhotoIdAndUserId(photo.getId(), userId));
    }

    private static String sanitize(String filename) {
        if (filename == null || filename.isBlank()) {
            return "photo";
        }
        String name = filename.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.replaceAll("[\\r\\n\"]", "");
        return name.substring(0, Math.min(name.length(), 255));
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > 500) {
            throw ApiException.validation("caption", "설명은 500자 이하여야 합니다.");
        }
        return trimmed;
    }

    public record Created(UUID id, String status, boolean duplicate) {
    }

    public record Duplicate(UUID photoId) {
    }

    public record PhotoCard(
            UUID id,
            String status,
            LocalDate takenOn,
            LocalDate countedOn,
            String caption,
            boolean hasThumbnail,
            long likeCount,
            boolean likedByMe) {
    }

    public record PhotoDetail(
            UUID id,
            String status,
            LocalDate takenOn,
            LocalDate countedOn,
            String caption,
            String originalFilename,
            long byteSize,
            String mimeType,
            java.time.LocalDateTime takenAtLocal,
            String takenSource,
            BigDecimal latitude,
            BigDecimal longitude,
            String gpsSource,
            UUID placeId,
            String cameraMake,
            String cameraModel,
            Integer width,
            Integer height,
            long likeCount,
            boolean likedByMe,
            Instant uploadedAt,
            String processingError) {
    }

    public record PhotoPage(List<PhotoCard> items, String nextCursor) {
    }

    public record StoredVariant(
            org.springframework.core.io.Resource resource,
            org.springframework.http.MediaType mediaType,
            String filename,
            boolean original) {
    }

    private record Cursor(LocalDate date, UUID id, boolean undated) {
        static Cursor parse(String raw) {
            if (raw == null || raw.isBlank()) {
                return new Cursor(LocalDate.of(9999, 12, 31), MAX_ID, false);
            }
            String[] parts = raw.split("\\|", 2);
            if (parts.length != 2) {
                throw ApiException.validation("cursor", "목록 위치가 올바르지 않습니다.");
            }
            UUID id = UUID.fromString(parts[1]);
            if ("none".equals(parts[0])) {
                return new Cursor(null, id, true);
            }
            return new Cursor(LocalDate.parse(parts[0]), id, false);
        }

        static String format(LocalDate takenOn, UUID id) {
            return (takenOn == null ? "none" : takenOn.toString()) + "|" + id;
        }
    }
}
