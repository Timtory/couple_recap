package com.ourmoments.photo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "photos")
public class Photo {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID coupleId;

    @Column(nullable = false)
    private UUID uploadedBy;

    @Column(nullable = false, length = 255)
    private String originalFilename;

    @Column(nullable = false, length = 64)
    private String contentHash;

    @Column(nullable = false)
    private long byteSize;

    @Column(nullable = false, length = 64)
    private String mimeType;

    @Column(nullable = false, length = 255)
    private String originalPath;

    @Column(length = 255)
    private String previewPath;

    @Column(length = 255)
    private String thumbnailPath;

    private LocalDate takenOn;

    @Column(nullable = false)
    private LocalDate countedOn;

    @Column(length = 500)
    private String caption;

    private UUID placeId;

    @Column(nullable = false, length = 20)
    private String status;

    private Instant deletedAt;

    private UUID deletedBy;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected Photo() {
    }

    public static Photo create(
            UUID id,
            UUID coupleId,
            UUID uploadedBy,
            String originalFilename,
            String contentHash,
            long byteSize,
            String mimeType,
            String originalPath,
            LocalDate takenOn,
            LocalDate countedOn,
            String caption) {
        Photo photo = new Photo();
        photo.id = id;
        photo.coupleId = coupleId;
        photo.uploadedBy = uploadedBy;
        photo.originalFilename = originalFilename;
        photo.contentHash = contentHash;
        photo.byteSize = byteSize;
        photo.mimeType = mimeType;
        photo.originalPath = originalPath;
        photo.takenOn = takenOn;
        photo.countedOn = countedOn;
        photo.caption = caption;
        photo.status = "STORED";
        return photo;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getCoupleId() {
        return coupleId;
    }

    public UUID getUploadedBy() {
        return uploadedBy;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public String getContentHash() {
        return contentHash;
    }

    public long getByteSize() {
        return byteSize;
    }

    public String getMimeType() {
        return mimeType;
    }

    public String getOriginalPath() {
        return originalPath;
    }

    public String getPreviewPath() {
        return previewPath;
    }

    public void setPreviewPath(String previewPath) {
        this.previewPath = previewPath;
    }

    public String getThumbnailPath() {
        return thumbnailPath;
    }

    public void setThumbnailPath(String thumbnailPath) {
        this.thumbnailPath = thumbnailPath;
    }

    public LocalDate getTakenOn() {
        return takenOn;
    }

    public void setTakenOn(LocalDate takenOn) {
        this.takenOn = takenOn;
    }

    public LocalDate getCountedOn() {
        return countedOn;
    }

    public void setCountedOn(LocalDate countedOn) {
        this.countedOn = countedOn;
    }

    public String getCaption() {
        return caption;
    }

    public void setCaption(String caption) {
        this.caption = caption;
    }

    public UUID getPlaceId() {
        return placeId;
    }

    public void setPlaceId(UUID placeId) {
        this.placeId = placeId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public void setDeletedAt(Instant deletedAt) {
        this.deletedAt = deletedAt;
    }

    public void setDeletedBy(UUID deletedBy) {
        this.deletedBy = deletedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
