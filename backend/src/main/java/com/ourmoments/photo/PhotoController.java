package com.ourmoments.photo;

import com.ourmoments.common.security.CurrentUser;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/photos")
public class PhotoController {

    private final CurrentUser currentUser;
    private final PhotoService photos;

    public PhotoController(CurrentUser currentUser, PhotoService photos) {
        this.currentUser = currentUser;
        this.photos = photos;
    }

    @PostMapping
    public ResponseEntity<?> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) LocalDate takenOn,
            @RequestParam(required = false) String caption,
            @RequestParam(required = false) BigDecimal latitude,
            @RequestParam(required = false) BigDecimal longitude) {
        Object result = photos.upload(currentUser, file, takenOn, caption, latitude, longitude);
        if (result instanceof PhotoService.Duplicate duplicate) {
            return ResponseEntity.status(409).body(new DuplicateBody(
                    "DUPLICATE_PHOTO", "이미 올린 사진입니다.", duplicate.photoId()));
        }
        return ResponseEntity.status(201).body(result);
    }

    @GetMapping
    public PhotoService.PhotoPage list(
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "30") int limit,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Boolean undated) {
        return photos.list(currentUser, cursor, limit, year, month, undated);
    }

    @GetMapping("/{id}")
    public PhotoService.PhotoDetail get(@PathVariable UUID id) {
        return photos.get(currentUser, id);
    }

    @PatchMapping("/{id}")
    public PhotoService.PhotoDetail update(@PathVariable UUID id, @RequestBody PhotoUpdate request) {
        return photos.update(
                currentUser,
                id,
                request.caption(),
                request.takenOn(),
                request.clearTakenOn(),
                request.latitude(),
                request.longitude(),
                request.clearLocation());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> hide(@PathVariable UUID id) {
        photos.hide(currentUser, id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/restore")
    public ResponseEntity<Void> restore(@PathVariable UUID id) {
        photos.restore(currentUser, id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/likes")
    public ResponseEntity<Void> like(@PathVariable UUID id) {
        photos.like(currentUser, id, true);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}/likes")
    public ResponseEntity<Void> unlike(@PathVariable UUID id) {
        photos.like(currentUser, id, false);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/processing/retry")
    public ResponseEntity<Void> retry(@PathVariable UUID id) {
        photos.retry(currentUser, id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/files/{variant}")
    public ResponseEntity<org.springframework.core.io.Resource> file(@PathVariable UUID id, @PathVariable String variant) {
        PhotoService.StoredVariant stored = photos.file(currentUser, id, variant);
        CacheControl cache = stored.original()
                ? CacheControl.noStore()
                : CacheControl.maxAge(java.time.Duration.ofDays(365)).cachePrivate().immutable();
        return ResponseEntity.ok()
                .contentType(stored.mediaType())
                .cacheControl(cache)
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition(stored.filename(), stored.original()))
                .body(stored.resource());
    }

    private static String disposition(String filename, boolean attachment) {
        String safe = filename == null ? "photo" : filename.replaceAll("[\\r\\n\\\\\"]", "");
        String ascii = safe.replaceAll("[^\\x20-\\x7E]", "_");
        String encoded = URLEncoder.encode(safe, StandardCharsets.UTF_8).replace("+", "%20");
        return (attachment ? "attachment" : "inline") + "; filename=\"" + ascii + "\"; filename*=UTF-8''" + encoded;
    }

    public record PhotoUpdate(
            String caption,
            LocalDate takenOn,
            Boolean clearTakenOn,
            BigDecimal latitude,
            BigDecimal longitude,
            Boolean clearLocation) {
    }

    public record DuplicateBody(String code, String message, UUID photoId) {
    }
}
