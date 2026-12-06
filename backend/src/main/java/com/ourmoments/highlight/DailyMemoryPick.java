package com.ourmoments.highlight;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "daily_memory_picks")
@IdClass(DailyMemoryPick.Key.class)
public class DailyMemoryPick {

    @Id
    private UUID coupleId;

    @Id
    private LocalDate pickDate;

    @Id
    private String slot;

    private UUID photoId;

    private UUID memoryId;

    protected DailyMemoryPick() {
    }

    public DailyMemoryPick(UUID coupleId, LocalDate pickDate, String slot, UUID photoId) {
        this.coupleId = coupleId;
        this.pickDate = pickDate;
        this.slot = slot;
        this.photoId = photoId;
    }

    public String getSlot() {
        return slot;
    }

    public UUID getPhotoId() {
        return photoId;
    }

    public UUID getMemoryId() {
        return memoryId;
    }

    public static class Key implements Serializable {
        private UUID coupleId;
        private LocalDate pickDate;
        private String slot;

        public Key() {
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key that
                    && coupleId.equals(that.coupleId)
                    && pickDate.equals(that.pickDate)
                    && slot.equals(that.slot);
        }

        @Override
        public int hashCode() {
            return coupleId.hashCode() * 31 + pickDate.hashCode() * 17 + slot.hashCode();
        }
    }
}
