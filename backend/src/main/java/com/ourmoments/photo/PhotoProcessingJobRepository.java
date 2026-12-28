package com.ourmoments.photo;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PhotoProcessingJobRepository extends JpaRepository<PhotoProcessingJob, PhotoProcessingJob.JobId> {

    java.util.List<PhotoProcessingJob> findByPhotoId(java.util.UUID photoId);

    @Query("""
            select job from PhotoProcessingJob job
            where job.status = 'PENDING' and job.jobType = :jobType and job.availableAt <= :now
            order by job.availableAt asc
            """)
    java.util.List<PhotoProcessingJob> nextPending(String jobType, Instant now, org.springframework.data.domain.Pageable pageable);
}
