package com.ourmoments.memory;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.UUID;

@Entity
@Table(name = "memory_tags")
@IdClass(MemoryTag.LinkId.class)
public class MemoryTag {

    @Id
    private UUID memoryId;

    @Id
    private UUID tagId;

    protected MemoryTag() {
    }

    public MemoryTag(UUID memoryId, UUID tagId) {
        this.memoryId = memoryId;
        this.tagId = tagId;
    }

    public UUID getTagId() {
        return tagId;
    }

    public static class LinkId implements Serializable {
        private UUID memoryId;
        private UUID tagId;

        public LinkId() {
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof LinkId that && memoryId.equals(that.memoryId) && tagId.equals(that.tagId);
        }

        @Override
        public int hashCode() {
            return memoryId.hashCode() * 31 + tagId.hashCode();
        }
    }
}
