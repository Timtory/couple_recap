package com.ourmoments.highlight;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.UUID;

@Entity
@Table(name = "monthly_highlights")
@IdClass(MonthlyHighlight.Key.class)
public class MonthlyHighlight {

    @Id
    private UUID coupleId;

    @Id
    private int year;

    @Id
    private int month;

    private UUID coverPhotoId;

    private boolean coverSelectedByUser;

    protected MonthlyHighlight() {
    }

    public MonthlyHighlight(UUID coupleId, int year, int month) {
        this.coupleId = coupleId;
        this.year = year;
        this.month = month;
    }

    public UUID getCoverPhotoId() {
        return coverPhotoId;
    }

    public void setCoverPhotoId(UUID coverPhotoId) {
        this.coverPhotoId = coverPhotoId;
    }

    public boolean isCoverSelectedByUser() {
        return coverSelectedByUser;
    }

    public void setCoverSelectedByUser(boolean coverSelectedByUser) {
        this.coverSelectedByUser = coverSelectedByUser;
    }

    public static class Key implements Serializable {
        private UUID coupleId;
        private int year;
        private int month;

        public Key() {
        }

        public Key(UUID coupleId, int year, int month) {
            this.coupleId = coupleId;
            this.year = year;
            this.month = month;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key that && coupleId.equals(that.coupleId) && year == that.year && month == that.month;
        }

        @Override
        public int hashCode() {
            return coupleId.hashCode() * 31 + year * 12 + month;
        }
    }
}
