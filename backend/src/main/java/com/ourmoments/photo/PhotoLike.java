package com.ourmoments.photo;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "photo_likes")
@IdClass(PhotoLike.LikeId.class)
public class PhotoLike {

    @Id
    private UUID photoId;

    @Id
    private UUID userId;

    private Instant createdAt;

    protected PhotoLike() {
    }

    public PhotoLike(UUID photoId, UUID userId) {
        this.photoId = photoId;
        this.userId = userId;
        this.createdAt = Instant.now();
    }

    public UUID getPhotoId() {
        return photoId;
    }

    public static class LikeId implements Serializable {
        private UUID photoId;
        private UUID userId;

        public LikeId() {
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof LikeId that && photoId.equals(that.photoId) && userId.equals(that.userId);
        }

        @Override
        public int hashCode() {
            return photoId.hashCode() * 31 + userId.hashCode();
        }
    }
}
