package com.ourmoments.memory;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.UUID;

@Entity
@Table(name = "memory_photos")
@IdClass(MemoryPhoto.LinkId.class)
public class MemoryPhoto {

    @Id
    private UUID memoryId;

    @Id
    private UUID photoId;

    private int position;

    protected MemoryPhoto() {
    }

    public MemoryPhoto(UUID memoryId, UUID photoId, int position) {
        this.memoryId = memoryId;
        this.photoId = photoId;
        this.position = position;
    }

    public UUID getMemoryId() {
        return memoryId;
    }

    public UUID getPhotoId() {
        return photoId;
    }

    public int getPosition() {
        return position;
    }

    public static class LinkId implements Serializable {
        private UUID memoryId;
        private UUID photoId;

        public LinkId() {
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof LinkId that && memoryId.equals(that.memoryId) && photoId.equals(that.photoId);
        }

        @Override
        public int hashCode() {
            return memoryId.hashCode() * 31 + photoId.hashCode();
        }
    }
}
