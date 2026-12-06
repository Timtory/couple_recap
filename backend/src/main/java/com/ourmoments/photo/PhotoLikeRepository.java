package com.ourmoments.photo;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PhotoLikeRepository extends JpaRepository<PhotoLike, PhotoLike.LikeId> {

    long countByPhotoId(UUID photoId);

    boolean existsByPhotoIdAndUserId(UUID photoId, UUID userId);

    void deleteByPhotoIdAndUserId(UUID photoId, UUID userId);
}
