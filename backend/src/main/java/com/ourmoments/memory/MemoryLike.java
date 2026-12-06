package com.ourmoments.memory;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "memory_likes")
@IdClass(MemoryLike.LikeId.class)
public class MemoryLike {

    @Id
    private UUID memoryId;

    @Id
    private UUID userId;

    private Instant createdAt;

    protected MemoryLike() {
    }

    public MemoryLike(UUID memoryId, UUID userId) {
        this.memoryId = memoryId;
        this.userId = userId;
        this.createdAt = Instant.now();
    }

    public static class LikeId implements Serializable {
        private UUID memoryId;
        private UUID userId;

        public LikeId() {
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof LikeId that && memoryId.equals(that.memoryId) && userId.equals(that.userId);
        }

        @Override
        public int hashCode() {
            return memoryId.hashCode() * 31 + userId.hashCode();
        }
    }
}
