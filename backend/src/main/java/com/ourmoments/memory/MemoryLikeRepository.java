package com.ourmoments.memory;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemoryLikeRepository extends JpaRepository<MemoryLike, MemoryLike.LikeId> {

    long countByMemoryId(UUID memoryId);

    boolean existsByMemoryIdAndUserId(UUID memoryId, UUID userId);

    void deleteByMemoryIdAndUserId(UUID memoryId, UUID userId);
}
