package com.ourmoments.photo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "photo_processing_jobs")
@IdClass(PhotoProcessingJob.JobId.class)
public class PhotoProcessingJob {

    @Id
    private UUID photoId;

    @Id
    private String jobType;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(nullable = false)
    private int attempts;

    @Column(nullable = false)
    private Instant availableAt;

    private Instant lockedAt;

    @Column(length = 300)
    private String lastError;

    protected PhotoProcessingJob() {
    }

    public static PhotoProcessingJob derivative(UUID photoId, Instant availableAt) {
        return pending(photoId, "DERIVATIVE", availableAt);
    }

    public static PhotoProcessingJob geocode(UUID photoId, Instant availableAt) {
        return pending(photoId, "GEOCODE", availableAt);
    }

    private static PhotoProcessingJob pending(UUID photoId, String jobType, Instant availableAt) {
        PhotoProcessingJob job = new PhotoProcessingJob();
        job.photoId = photoId;
        job.jobType = jobType;
        job.status = "PENDING";
        job.attempts = 0;
        job.availableAt = availableAt;
        return job;
    }

    public UUID getPhotoId() {
        return photoId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public int getAttempts() {
        return attempts;
    }

    public void setAttempts(int attempts) {
        this.attempts = attempts;
    }

    public void setAvailableAt(Instant availableAt) {
        this.availableAt = availableAt;
    }

    public Instant getLockedAt() {
        return lockedAt;
    }

    public void setLockedAt(Instant lockedAt) {
        this.lockedAt = lockedAt;
    }

    public String getJobType() {
        return jobType;
    }

    public String getLastError() {
        return lastError;
    }

    public void setLastError(String lastError) {
        this.lastError = lastError;
    }

    public static class JobId implements Serializable {
        private UUID photoId;
        private String jobType;

        public JobId() {
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof JobId that)) {
                return false;
            }
            return photoId.equals(that.photoId) && jobType.equals(that.jobType);
        }

        @Override
        public int hashCode() {
            return photoId.hashCode() * 31 + jobType.hashCode();
        }
    }
}
